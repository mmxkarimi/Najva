fn main() {
    println!("cargo::rerun-if-changed=build.rs");

    let target_os = std::env::var("CARGO_CFG_TARGET_OS").unwrap_or_default();
    if target_os == "android" {
        println!("cargo::rustc-link-arg-cdylib=-Wl,-soname,libtinyasr.so");
        println!("cargo::rustc-link-arg-cdylib=-Wl,-z,max-page-size=16384");
        println!("cargo::rustc-link-arg-cdylib=-Wl,-z,common-page-size=16384");

        // no_std cdylib builds call libc/libm directly via no_std_runtime.rs and compat.rs.
        if std::env::var_os("CARGO_FEATURE_STD").is_none() {
            println!("cargo::rustc-link-lib=c");
            println!("cargo::rustc-link-lib=m");
        }
    }
}
