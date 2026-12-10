import AppKit

typealias CreateIsolate = @convention(c) (
    UnsafeMutableRawPointer?,
    UnsafeMutablePointer<OpaquePointer?>?,
    UnsafeMutablePointer<OpaquePointer?>?
) -> Int32
typealias Entry = @convention(c) (OpaquePointer?) -> Void

let dir = Bundle.main.executableURL!.deletingLastPathComponent()
let libPath = dir.appendingPathComponent("libkindcalendar.dylib").path

guard let handle = dlopen(libPath, RTLD_NOW),
      let createSym = dlsym(handle, "graal_create_isolate"),
      let entrySym = dlsym(handle, "kindcalendar_main") else {
    fatalError("Failed to load \(libPath): \(String(cString: dlerror()))")
}

let createIsolate = unsafeBitCast(createSym, to: CreateIsolate.self)
let entry = unsafeBitCast(entrySym, to: Entry.self)

let app = NSApplication.shared
app.setActivationPolicy(.regular)

Thread.detachNewThread {
    var isolate: OpaquePointer? = nil
    var thread: OpaquePointer? = nil
    guard createIsolate(nil, &isolate, &thread) == 0 else {
        fatalError("graal_create_isolate failed")
    }
    entry(thread)
    exit(0)
}

app.run()
