//! Zero-dependency Android JNI bridge for `ir.mmxkarimi.najva.asr.TinyAsrNative`.
//! Compiled directly into `libtinyasr.so` on Android targets (`std` + `c-api`).
#![allow(unsafe_code)]

use alloc::boxed::Box;
use alloc::string::String;
use alloc::vec::Vec;
use core::ffi::{c_char, c_void, CStr};
use std::time::Instant;

use crate::ffi::events_json;
use crate::lid::Model as LidModel;
use crate::{Models, Options, Session};

type JniEnv = *const *const *const c_void;
type JObject = *mut c_void;
type JString = *mut c_void;
type JFloatArray = *mut c_void;
type JInt = i32;
type JLong = i64;
type JBoolean = u8;
type JSize = i32;

// Frozen JNI 1.6 JNINativeInterface vtable indices (0-based).
const IDX_NEW_STRING_UTF: usize = 167;
const IDX_GET_STRING_UTF_CHARS: usize = 169;
const IDX_RELEASE_STRING_UTF_CHARS: usize = 170;
const IDX_GET_ARRAY_LENGTH: usize = 171;
const IDX_GET_FLOAT_ARRAY_REGION: usize = 205;

type FnNewStringUtf = unsafe extern "C" fn(JniEnv, *const c_char) -> JString;
type FnGetStringUtfChars = unsafe extern "C" fn(JniEnv, JString, *mut JBoolean) -> *const c_char;
type FnReleaseStringUtfChars = unsafe extern "C" fn(JniEnv, JString, *const c_char);
type FnGetArrayLength = unsafe extern "C" fn(JniEnv, JObject) -> JSize;
type FnGetFloatArrayRegion = unsafe extern "C" fn(JniEnv, JFloatArray, JSize, JSize, *mut f32);

struct JniSession {
    // Models pointer is owned by Java/Kotlin and must outlive the session.
    s: Session<'static>,
}

unsafe fn jni_fn<T: Copy>(env: JniEnv, index: usize) -> T {
    unsafe {
        let table = *env;
        let ptr = *table.add(index);
        core::mem::transmute_copy(&ptr)
    }
}

unsafe fn jstring_to_string(env: JniEnv, jstr: JString) -> Option<String> {
    if env.is_null() || jstr.is_null() {
        return None;
    }
    let get: FnGetStringUtfChars = unsafe { jni_fn(env, IDX_GET_STRING_UTF_CHARS) };
    let release: FnReleaseStringUtfChars = unsafe { jni_fn(env, IDX_RELEASE_STRING_UTF_CHARS) };
    let chars = unsafe { get(env, jstr, core::ptr::null_mut()) };
    if chars.is_null() {
        return None;
    }
    let s = unsafe { CStr::from_ptr(chars) }.to_str().ok().map(String::from);
    unsafe { release(env, jstr, chars) };
    s
}

unsafe fn str_to_jstring(env: JniEnv, s: &str) -> JString {
    if env.is_null() {
        return core::ptr::null_mut();
    }
    let mut buf = Vec::with_capacity(s.len() + 1);
    for &b in s.as_bytes() {
        buf.push(if b == 0 { b' ' } else { b });
    }
    buf.push(0);
    let new_str: FnNewStringUtf = unsafe { jni_fn(env, IDX_NEW_STRING_UTF) };
    unsafe { new_str(env, buf.as_ptr() as *const c_char) }
}

unsafe fn read_float_array(env: JniEnv, arr: JFloatArray, length: JInt) -> Vec<f32> {
    if env.is_null() || arr.is_null() || length <= 0 {
        return Vec::new();
    }
    let get_len: FnGetArrayLength = unsafe { jni_fn(env, IDX_GET_ARRAY_LENGTH) };
    let total = unsafe { get_len(env, arr) };
    let count = length.min(total);
    if count <= 0 {
        return Vec::new();
    }
    let mut buf = alloc::vec![0.0f32; count as usize];
    let get_region: FnGetFloatArrayRegion = unsafe { jni_fn(env, IDX_GET_FLOAT_ARRAY_REGION) };
    unsafe { get_region(env, arr, 0, count, buf.as_mut_ptr()) };
    buf
}

unsafe extern "C" {
    fn sched_setaffinity(pid: i32, cpusetsize: usize, mask: *const usize) -> i32;
}

fn pin_current_thread_to_big_cores() -> i32 {
    let mut caps = Vec::new();
    let mut max_cap = 0i32;
    for cpu in 0..128usize {
        let path = alloc::format!("/sys/devices/system/cpu/cpu{cpu}/cpu_capacity");
        let Ok(raw) = std::fs::read_to_string(&path) else {
            break;
        };
        let cap = raw.trim().parse::<i32>().unwrap_or(0);
        if cap > max_cap {
            max_cap = cap;
        }
        caps.push(cap);
    }
    if max_cap <= 0 || caps.is_empty() {
        return 0;
    }
    let bits_per_word = usize::BITS as usize;
    let mut mask = [0usize; 16];
    let mut big = 0i32;
    for (i, &cap) in caps.iter().enumerate() {
        if cap * 10 >= max_cap * 9 {
            let word = i / bits_per_word;
            let bit = i % bits_per_word;
            if word < mask.len() {
                mask[word] |= 1usize << bit;
                big += 1;
            }
        }
    }
    if big > 0 {
        unsafe {
            let _ = sched_setaffinity(0, core::mem::size_of_val(&mask), mask.as_ptr());
        }
    }
    big
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeVersion(
    _env: JniEnv,
    _thiz: JObject,
) -> JInt {
    crate::version() as JInt
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativePinToBigCores(
    _env: JniEnv,
    _thiz: JObject,
) -> JInt {
    pin_current_thread_to_big_cores()
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeLoadModels(
    env: JniEnv,
    _thiz: JObject,
    asr_path: JString,
    vad_path: JString,
    threads: JInt,
) -> JLong {
    let Some(asr) = (unsafe { jstring_to_string(env, asr_path) }) else {
        return 0;
    };
    let Some(vad) = (unsafe { jstring_to_string(env, vad_path) }) else {
        return 0;
    };
    match Models::load_file(&asr, &vad) {
        Ok(mut models) => {
            if threads > 1 {
                models.set_threads(threads as usize);
            }
            Box::into_raw(Box::new(models)) as usize as JLong
        }
        Err(_) => 0,
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeFreeModels(
    _env: JniEnv,
    _thiz: JObject,
    models_ptr: JLong,
) {
    if models_ptr != 0 {
        let ptr = models_ptr as usize as *mut Models;
        drop(unsafe { Box::from_raw(ptr) });
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeSessionNew(
    env: JniEnv,
    _thiz: JObject,
    models_ptr: JLong,
    lang: JString,
    beam: JInt,
    low_cpu: JBoolean,
) -> JLong {
    if models_ptr == 0 {
        return 0;
    }
    let Some(lang_str) = (unsafe { jstring_to_string(env, lang) }) else {
        return 0;
    };
    let models_ref: &'static Models = unsafe { &*(models_ptr as usize as *const Models) };
    let started = Instant::now();
    let mut opt = Options::default();
    opt.clock = Some(Box::new(move || started.elapsed().as_secs_f64()));
    if beam > 0 {
        opt.beam = beam as usize;
    }
    opt.low_cpu = low_cpu != 0;
    match Session::new(models_ref, &lang_str, opt) {
        Ok(s) => Box::into_raw(Box::new(JniSession { s })) as usize as JLong,
        Err(_) => 0,
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeSessionPush(
    env: JniEnv,
    _thiz: JObject,
    session_ptr: JLong,
    pcm: JFloatArray,
    length: JInt,
) -> JString {
    if session_ptr == 0 {
        return unsafe { str_to_jstring(env, "[]") };
    }
    let samples = unsafe { read_float_array(env, pcm, length) };
    if samples.is_empty() {
        return unsafe { str_to_jstring(env, "[]") };
    }
    let session = unsafe { &mut *(session_ptr as usize as *mut JniSession) };
    let json = events_json(&session.s.push(&samples));
    unsafe { str_to_jstring(env, &json) }
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeSessionFinish(
    env: JniEnv,
    _thiz: JObject,
    session_ptr: JLong,
) -> JString {
    if session_ptr == 0 {
        return unsafe { str_to_jstring(env, "[]") };
    }
    let session = unsafe { &mut *(session_ptr as usize as *mut JniSession) };
    let json = events_json(&session.s.finish());
    unsafe { str_to_jstring(env, &json) }
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeSessionFree(
    _env: JniEnv,
    _thiz: JObject,
    session_ptr: JLong,
) {
    if session_ptr != 0 {
        let ptr = session_ptr as usize as *mut JniSession;
        drop(unsafe { Box::from_raw(ptr) });
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeLidLoadFile(
    env: JniEnv,
    _thiz: JObject,
    lid_path: JString,
    vad_path: JString,
    threads: JInt,
) -> JLong {
    let Some(lid_p) = (unsafe { jstring_to_string(env, lid_path) }) else {
        return 0;
    };
    let Some(vad_p) = (unsafe { jstring_to_string(env, vad_path) }) else {
        return 0;
    };
    let Ok(lid_bytes) = std::fs::read(&lid_p) else {
        return 0;
    };
    let Ok(mut model) = LidModel::from_bytes(&lid_bytes) else {
        return 0;
    };
    if let Ok(vad_bytes) = std::fs::read(&vad_p) {
        let _ = model.set_vad(&vad_bytes);
    }
    if threads > 1 {
        model.set_threads(threads as usize);
    }
    Box::into_raw(Box::new(model)) as usize as JLong
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeLidDetect(
    env: JniEnv,
    _thiz: JObject,
    lid_ptr: JLong,
    pcm: JFloatArray,
    length: JInt,
    candidates: JString,
) -> JString {
    if lid_ptr == 0 {
        return core::ptr::null_mut();
    }
    let samples = unsafe { read_float_array(env, pcm, length) };
    if samples.is_empty() {
        return core::ptr::null_mut();
    }
    let list_str = unsafe { jstring_to_string(env, candidates) }.unwrap_or_default();
    let allowed: Vec<&str> = list_str
        .split(',')
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .collect();
    let model = unsafe { &*(lid_ptr as usize as *const LidModel) };
    match model.detect(&samples, &allowed) {
        Some((lang, _p)) => unsafe { str_to_jstring(env, &lang) },
        None => core::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn Java_ir_mmxkarimi_najva_asr_TinyAsrNative_nativeLidFree(
    _env: JniEnv,
    _thiz: JObject,
    lid_ptr: JLong,
) {
    if lid_ptr != 0 {
        let ptr = lid_ptr as usize as *mut LidModel;
        drop(unsafe { Box::from_raw(ptr) });
    }
}
