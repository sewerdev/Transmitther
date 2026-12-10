fn main() {
    let root = "byedpi";
    let mut build = cc::Build::new();
    for file in ["main.c", "proxy.c", "desync.c", "extend.c", "packets.c", "mpool.c", "conev.c"] {
        build.file(format!("{root}/{file}"));
    }
    build
        .include(root)
        .include(".")
        .define("ANDROID_APP", None)
        .flag("-std=c99")
        .flag("-O2")
        .flag("-Wno-unused-parameter")
        .file("byedpi_jni.c")
        .compile("byedpi_embedded");
    println!("cargo:rustc-link-lib=log");
    println!("cargo:rustc-link-arg=-Wl,--wrap=daemon");
    println!("cargo:rerun-if-changed=byedpi");
    println!("cargo:rerun-if-changed=byedpi_jni.c");
}
