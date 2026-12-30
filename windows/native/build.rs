fn main() {
    println!("cargo:rerun-if-changed=app.ico");
    winresource::WindowsResource::new()
        .set_icon("app.ico")
        .set("CompanyName", "Milad Mozaffari")
        .set("ProductName", "FloatingMic")
        .set("FileDescription", "FloatingMic offline voice typing")
        .compile()
        .unwrap();
}
