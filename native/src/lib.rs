use anyhow::{anyhow, Result};
use jni::{objects::{JByteArray, JClass, JObjectArray, JString}, sys::{jint, jstring}, JNIEnv};
use librqbit::{api::{Api, ApiTorrentListOpts, TorrentIdOrHash}, limits::LimitsConfig, AddTorrent, AddTorrentOptions, AddTorrentResponse, Session, SessionOptions, SessionPersistenceConfig};
use serde_json::{json, Value};
use std::{borrow::Cow, collections::HashMap, ffi::CString, net::SocketAddr, num::NonZeroU32, os::raw::c_char, path::PathBuf, sync::{LazyLock, Mutex}, time::Duration};
use tokio::runtime::Runtime;

struct Engine { rt: Runtime, api: Api }
static ENGINE: Mutex<Option<Engine>> = Mutex::new(None);

struct FileSelection {
    bytes: Vec<u8>,
    peers: Vec<SocketAddr>,
    details: Value,
    count: usize,
}
#[derive(Default)]
struct MagnetState {
    pending: usize,
    error: Option<String>,
    selections: HashMap<String, FileSelection>,
}
static MAGNET_STATE: LazyLock<Mutex<MagnetState>> = LazyLock::new(|| Mutex::new(MagnetState::default()));

unsafe extern "C" {
    fn transmitter_byedpi_run(argc: i32, argv: *mut *mut c_char) -> i32;
    fn transmitter_byedpi_stop() -> i32;
}

#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_runByedpiProxy(mut env: JNIEnv, _: JClass, args: JObjectArray) -> jint {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> jni::errors::Result<jint> {
        let len = env.get_array_length(&args)?;
        if len <= 0 { return Ok(-1); }
        let mut values = Vec::with_capacity(len as usize);
        for i in 0..len {
            let value = JString::from(env.get_object_array_element(&args, i)?);
            let value: String = env.get_string(&value)?.into();
            values.push(CString::new(value).map_err(|_| jni::errors::Error::NullPtr("argument contains NUL"))?);
        }
        let mut pointers: Vec<*mut c_char> = values.iter().map(|value| value.as_ptr() as *mut c_char).collect();
        Ok(unsafe { transmitter_byedpi_run(pointers.len() as i32, pointers.as_mut_ptr()) })
    }));
    result.ok().and_then(Result::ok).unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_stopByedpiProxy(_: JNIEnv, _: JClass) -> jint {
    unsafe { transmitter_byedpi_stop() }
}

fn with_engine<T>(f: impl FnOnce(&Engine) -> Result<T>) -> Result<T> {
    let guard = ENGINE.lock().map_err(|_| anyhow!("Engine lock poisoned"))?;
    f(guard.as_ref().ok_or_else(|| anyhow!("Engine not started"))?)
}
fn reply(env: &mut JNIEnv, f: impl FnOnce(&mut JNIEnv) -> Result<Value>) -> jstring {
    let response = match std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| f(env))) {
        Ok(Ok(value)) => json!({"ok":true,"data":value}),
        Ok(Err(e)) => json!({"ok":false,"error":format!("{e:#}")}),
        Err(_) => json!({"ok":false,"error":"Внутренняя ошибка"}),
    };
    env.new_string(response.to_string()).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}
#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_init(mut env: JNIEnv, _: JClass, output: JString, state: JString, download_limit_kib: jni::sys::jlong, upload_limit_kib: jni::sys::jlong, socks_proxy_url: JString) -> jstring {
    reply(&mut env, |env| {
        let output: String = env.get_string(&output)?.into();
        let state: String = env.get_string(&state)?.into();
        let socks_proxy_url: String = env.get_string(&socks_proxy_url)?.into();
        let mut guard = ENGINE.lock().map_err(|_| anyhow!("Engine lock poisoned"))?;
        if guard.is_some() { return Ok(json!(null)); }
        std::fs::create_dir_all(&output)?;
        std::fs::create_dir_all(&state)?;
        let rt = tokio::runtime::Builder::new_multi_thread().worker_threads(3).enable_all().build()?;
        let session = rt.block_on(async {
            Session::new_with_opts(PathBuf::from(output), SessionOptions {
                persistence: Some(SessionPersistenceConfig::Json { folder: Some(PathBuf::from(state)) }),
                fastresume: true,
                disable_dht_persistence: true,
                listen_port_range: Some(49160..49200),
                enable_upnp_port_forwarding: false,
                ratelimits: LimitsConfig {
                    download_bps: limit_from_kib(download_limit_kib),
                    upload_bps: limit_from_kib(upload_limit_kib),
                },
                socks_proxy_url: if socks_proxy_url.trim().is_empty() { None } else { Some(socks_proxy_url.trim().to_owned()) },
                ..Default::default()
            }).await
        })?;
        *guard = Some(Engine { rt, api: Api::new(session, None) });
        if let Ok(mut state) = MAGNET_STATE.lock() { state.pending = 0; state.error = None; state.selections.clear(); }
        Ok(json!(null))
    })
}
fn limit_from_kib(value: i64) -> Option<NonZeroU32> {
    if value <= 0 { return None; }
    NonZeroU32::new((value as u64).saturating_mul(1024).min(u32::MAX as u64) as u32)
}
fn add(engine: &Engine, item: AddTorrent<'_>) -> Result<Value> {
    engine.rt.block_on(async {
        let result = tokio::time::timeout(Duration::from_secs(90), engine.api.api_add_torrent(item, None)).await??;
        Ok(serde_json::to_value(result)?)
    })
}
#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_addMagnet(mut env: JNIEnv, _: JClass, magnet: JString) -> jstring {
    reply(&mut env, |env| {
        let magnet: String = env.get_string(&magnet)?.into();
        if !magnet.starts_with("magnet:?") { return Err(anyhow!("Expected magnet URI")); }
        let (api, handle) = {
            let guard = ENGINE.lock().map_err(|_| anyhow!("Engine lock poisoned"))?;
            let engine = guard.as_ref().ok_or_else(|| anyhow!("Engine not started"))?;
            (engine.api.clone(), engine.rt.handle().clone())
        };
        {
            let mut state = MAGNET_STATE.lock().map_err(|_| anyhow!("Magnet state lock poisoned"))?;
            state.pending += 1;
            state.error = None;
        }
        handle.spawn(async move {
            let result = tokio::time::timeout(Duration::from_secs(60), async {
                let response = api.session().add_torrent(
                    AddTorrent::from_url(Cow::Owned(magnet)),
                    Some(AddTorrentOptions { list_only: true, ..Default::default() }),
                ).await?;
                match response {
                    AddTorrentResponse::AlreadyManaged(_, _) => Ok(()),
                    AddTorrentResponse::ListOnly(metadata) => {
                        let bytes = metadata.torrent_bytes.to_vec();
                        let preview = api.api_add_torrent(
                            AddTorrent::from_bytes(bytes.clone()),
                            Some(AddTorrentOptions { list_only: true, ..Default::default() }),
                        ).await?;
                        let count = preview.details.files.as_ref().map_or(0, Vec::len);
                        if count == 0 { return Err(anyhow!("Torrent contains no files")); }
                        if count == 1 {
                            api.api_add_torrent(AddTorrent::from_bytes(bytes), Some(AddTorrentOptions {
                                initial_peers: Some(metadata.seen_peers), ..Default::default()
                            })).await?;
                        } else {
                            let token = preview.details.info_hash.clone();
                            let selection = FileSelection {
                                bytes, peers: metadata.seen_peers,
                                details: serde_json::to_value(preview.details)?, count,
                            };
                            MAGNET_STATE.lock().map_err(|_| anyhow!("Magnet state lock poisoned"))?
                                .selections.insert(token, selection);
                        }
                        Ok::<(), anyhow::Error>(())
                    }
                    AddTorrentResponse::Added(_, _) => Err(anyhow!("Unexpected metadata response")),
                }
            }).await;
            let message = match result {
                Ok(Ok(())) => None,
                Ok(Err(error)) => Some(format!("Не удалось получить информацию: {error}")),
                Err(_) => Some("Источники не ответили за минуту. Проверьте ссылку и подключение.".to_string()),
            };
            if let Ok(mut state) = MAGNET_STATE.lock() {
                state.pending = state.pending.saturating_sub(1);
                state.error = message;
            }
        });
        Ok(json!({"scheduled": true}))
    })
}
#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_addFile(mut env: JNIEnv, _: JClass, bytes: JByteArray) -> jstring {
    reply(&mut env, |env| {
        let data = env.convert_byte_array(&bytes)?;
        if data.is_empty() || data.len() > 16 * 1024 * 1024 { return Err(anyhow!("Invalid torrent file size")); }
        with_engine(|e| add(e, AddTorrent::from_bytes(data)))
    })
}
#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_snapshot(mut env: JNIEnv, _: JClass) -> jstring {
    reply(&mut env, |_| with_engine(|e| {
        let mut data = serde_json::to_value(e.api.api_torrent_list_ext(ApiTorrentListOpts { with_stats: true }))?;
        let trackers = e.api.session().with_torrents(|torrents| {
            torrents.map(|(id, torrent)| (id, torrent.shared().trackers.iter().map(ToString::to_string).collect::<Vec<_>>())).collect::<HashMap<usize, Vec<String>>>()
        });
        if let Some(items) = data.get_mut("torrents").and_then(Value::as_array_mut) {
            for item in items {
                if let Some(id) = item.get("id").and_then(Value::as_u64).map(|id| id as usize) {
                    if let Some(urls) = trackers.get(&id) {
                        if let Some(object) = item.as_object_mut() { object.insert("trackers".into(), json!(urls)); }
                    }
                }
            }
        }
        let state = MAGNET_STATE.lock().map_err(|_| anyhow!("Magnet state lock poisoned"))?;
        if let Some(object) = data.as_object_mut() {
            object.insert("magnet_pending".into(), json!(state.pending));
            object.insert("magnet_error".into(), json!(state.error));
            let selections: Vec<Value> = state.selections.iter().map(|(token, selection)|
                json!({"token": token, "details": selection.details})
            ).collect();
            object.insert("file_selections".into(), json!(selections));
        }
        Ok(data)
    }))
}
#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_action(mut env: JNIEnv, _: JClass, id: jint, op: JString) -> jstring {
    reply(&mut env, |env| {
        if id < 0 { return Err(anyhow!("Invalid torrent ID")); }
        let op: String = env.get_string(&op)?.into();
        let id = TorrentIdOrHash::Id(id as usize);
        with_engine(|e| e.rt.block_on(async {
            match op.as_str() {
                "pause" => { e.api.api_torrent_action_pause(id).await?; },
                "resume" => { e.api.api_torrent_action_start(id).await?; },
                "forget" => { e.api.api_torrent_action_forget(id).await?; },
                "delete" => { e.api.api_torrent_action_delete(id).await?; },
                _ => return Err(anyhow!("Invalid action")),
            }
            Ok(json!(null))
        }))
    })
}
#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_shutdown(mut env: JNIEnv, _: JClass) -> jstring {
    reply(&mut env, |_| {
        let mut guard = ENGINE.lock().map_err(|_| anyhow!("Engine lock poisoned"))?;
        if let Some(e) = guard.take() {
            e.rt.block_on(e.api.session().stop());
            e.rt.shutdown_timeout(Duration::from_secs(5));
        }
        if let Ok(mut state) = MAGNET_STATE.lock() { state.pending = 0; state.selections.clear(); }
        Ok(json!(null))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_selectFiles(mut env: JNIEnv, _: JClass, token: JString, indices: JString) -> jstring {
    reply(&mut env, |env| {
        let token: String = env.get_string(&token)?.into();
        let indices: String = env.get_string(&indices)?.into();
        let selected: Vec<usize> = serde_json::from_str(&indices)?;
        let (bytes, peers) = {
            let state = MAGNET_STATE.lock().map_err(|_| anyhow!("Magnet state lock poisoned"))?;
            let selection = state.selections.get(&token).ok_or_else(|| anyhow!("Selection expired"))?;
            if selected.is_empty() || selected.iter().any(|&i| i >= selection.count) {
                return Err(anyhow!("Select at least one valid file"));
            }
            (selection.bytes.clone(), selection.peers.clone())
        };
        let result = with_engine(|e| e.rt.block_on(async {
            let result = e.api.api_add_torrent(AddTorrent::from_bytes(bytes), Some(AddTorrentOptions {
                only_files: Some(selected), initial_peers: Some(peers), ..Default::default()
            })).await?;
            Ok(serde_json::to_value(result)?)
        }))?;
        MAGNET_STATE.lock().map_err(|_| anyhow!("Magnet state lock poisoned"))?.selections.remove(&token);
        Ok(result)
    })
}

#[no_mangle]
pub extern "system" fn Java_com_transmitter_NativeEngine_cancelSelection(mut env: JNIEnv, _: JClass, token: JString) -> jstring {
    reply(&mut env, |env| {
        let token: String = env.get_string(&token)?.into();
        MAGNET_STATE.lock().map_err(|_| anyhow!("Magnet state lock poisoned"))?.selections.remove(&token);
        Ok(json!(null))
    })
}
