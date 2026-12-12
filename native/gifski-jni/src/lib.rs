//! JNI bridge from `io.github.xgifsaver.encode.GifskiEncoder` to gifski.

use gifski::collector::{ImgVec, RGBA8};
use gifski::progress::ProgressReporter;
use gifski::{Collector, Repeat, Settings};
use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jdouble, jint, jlong};
use jni::JNIEnv;
use std::fs::File;
use std::io::BufWriter;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::thread::JoinHandle;

struct Encoder {
    collector: Option<Collector>,
    writer: Option<JoinHandle<Result<(), String>>>,
    aborted: Arc<AtomicBool>,
}

struct AbortFlag(Arc<AtomicBool>);

impl ProgressReporter for AbortFlag {
    fn increase(&mut self) -> bool {
        !self.0.load(Ordering::Relaxed)
    }
    fn done(&mut self, _msg: &str) {}
}

fn throw(env: &mut JNIEnv, msg: impl AsRef<str>) {
    let _ = env.throw_new("java/io/IOException", msg.as_ref());
}

#[no_mangle]
pub extern "system" fn Java_io_github_xgifsaver_encode_GifskiEncoder_nativeNew(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jlong {
    let path: String = match env.get_string(&path) {
        Ok(p) => p.into(),
        Err(e) => {
            throw(&mut env, format!("invalid path: {e}"));
            return 0;
        }
    };
    let file = match File::create(&path) {
        Ok(f) => f,
        Err(e) => {
            throw(&mut env, format!("cannot create {path}: {e}"));
            return 0;
        }
    };
    let settings = Settings { width: None, height: None, quality: 100, fast: false, repeat: Repeat::Infinite };
    let (collector, writer) = match gifski::new(settings) {
        Ok(pair) => pair,
        Err(e) => {
            throw(&mut env, format!("gifski: {e}"));
            return 0;
        }
    };
    let aborted = Arc::new(AtomicBool::new(false));
    let flag = aborted.clone();
    let thread = std::thread::spawn(move || {
        writer.write(BufWriter::new(file), &mut AbortFlag(flag)).map_err(|e| e.to_string())
    });
    Box::into_raw(Box::new(Encoder { collector: Some(collector), writer: Some(thread), aborted })) as jlong
}

#[no_mangle]
pub extern "system" fn Java_io_github_xgifsaver_encode_GifskiEncoder_nativeAddFrame(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    index: jint,
    rgba: JByteArray,
    width: jint,
    height: jint,
    pts: jdouble,
) {
    let encoder = unsafe { &mut *(handle as *mut Encoder) };
    let bytes = match env.convert_byte_array(&rgba) {
        Ok(b) => b,
        Err(e) => return throw(&mut env, format!("frame: {e}")),
    };
    let (w, h) = (width as usize, height as usize);
    if bytes.len() != w * h * 4 {
        return throw(&mut env, "frame size mismatch");
    }
    let pixels: Vec<RGBA8> = bytes.chunks_exact(4).map(|c| RGBA8::new(c[0], c[1], c[2], c[3])).collect();
    let Some(collector) = encoder.collector.as_ref() else {
        return throw(&mut env, "encoder already finished");
    };
    if let Err(e) = collector.add_frame_rgba(index as usize, ImgVec::new(pixels, w, h), pts) {
        throw(&mut env, format!("gifski: {e}"));
    }
}

fn finish(encoder: &mut Encoder) -> Result<(), String> {
    drop(encoder.collector.take());
    match encoder.writer.take() {
        Some(t) => t.join().map_err(|_| "gifski writer panicked".to_string())?,
        None => Ok(()),
    }
}

#[no_mangle]
pub extern "system" fn Java_io_github_xgifsaver_encode_GifskiEncoder_nativeFinish(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    let mut encoder = unsafe { Box::from_raw(handle as *mut Encoder) };
    if let Err(e) = finish(&mut encoder) {
        throw(&mut env, format!("gifski: {e}"));
    }
}

#[no_mangle]
pub extern "system" fn Java_io_github_xgifsaver_encode_GifskiEncoder_nativeAbort(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    let mut encoder = unsafe { Box::from_raw(handle as *mut Encoder) };
    encoder.aborted.store(true, Ordering::Relaxed);
    let _ = finish(&mut encoder);
}
