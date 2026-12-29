use libloading::{Library, Symbol};
use std::collections::HashMap;
use std::ffi::{c_char, c_double, c_int, c_void, CStr, CString};
use std::path::PathBuf;
use std::ptr;

#[repr(C)]
pub struct MpvEvent {
    pub event_id: c_int,
    pub error: c_int,
    pub reply_userdata: u64,
    pub data: *mut c_void,
}

#[repr(C)]
pub struct MpvEventEndFile {
    pub reason: c_int,
    pub error: c_int,
}

pub const MPV_EVENT_NONE: c_int = 0;
pub const MPV_EVENT_SHUTDOWN: c_int = 1;
pub const MPV_EVENT_END_FILE: c_int = 7;
pub const MPV_EVENT_PROPERTY_CHANGE: c_int = 22;
pub const MPV_END_FILE_REASON_ERROR: c_int = 4;

pub const MPV_FORMAT_STRING: c_int = 1;

pub fn subtitle_track_mpv_value(track_id: Option<i64>) -> String {
    match track_id {
        Some(id) if id > 0 => id.to_string(),
        _ => "no".to_string(),
    }
}

pub fn build_mpv_header_fields(headers: &HashMap<String, String>) -> (Option<String>, Option<String>, Option<String>) {
    let mut ua: Option<String> = None;
    let mut referer: Option<String> = None;
    let mut extra_pairs: Vec<String> = Vec::new();

    for (k, v) in headers {
        let lower = k.trim().to_lowercase();
        let clean_key = k.trim().replace(['\r', '\n'], "");
        let clean_val = v.trim().replace(['\r', '\n'], "");
        if lower == "user-agent" {
            ua = Some(clean_val);
        } else if lower == "referer" {
            referer = Some(clean_val);
        } else if !clean_key.is_empty() {
            extra_pairs.push(format!("{clean_key}: {}", clean_val.replace(',', "%2C")));
        }
    }
    let fields = if extra_pairs.is_empty() {
        None
    } else {
        Some(extra_pairs.join(","))
    };
    (ua, referer, fields)
}

pub fn locate_mpv_dll() -> Option<PathBuf> {
    let candidates = ["mpv-2.dll", "libmpv-2.dll"];
    if let Ok(exe) = std::env::current_exe() {
        if let Some(dir) = exe.parent() {
            for name in candidates {
                let p = dir.join(name);
                if p.exists() {
                    return Some(p);
                }
                let p_libs = dir.join("libs").join(name);
                if p_libs.exists() {
                    return Some(p_libs);
                }
            }
        }
    }
    None
}

struct MpvFnTable {
    initialize: unsafe extern "C" fn(*mut c_void) -> c_int,
    set_option_string: unsafe extern "C" fn(*mut c_void, *const c_char, *const c_char) -> c_int,
    set_property_string: unsafe extern "C" fn(*mut c_void, *const c_char, *const c_char) -> c_int,
    get_property_string: unsafe extern "C" fn(*mut c_void, *const c_char) -> *mut c_char,
    free: unsafe extern "C" fn(*mut c_void),
    command: unsafe extern "C" fn(*mut c_void, *const *const c_char) -> c_int,
    wait_event: unsafe extern "C" fn(*mut c_void, c_double) -> *const MpvEvent,
    terminate_destroy: unsafe extern "C" fn(*mut c_void),
}

impl MpvFnTable {
    unsafe fn load(lib: &Library) -> Result<Self, String> {
        let initialize: Symbol<unsafe extern "C" fn(*mut c_void) -> c_int> =
            lib.get(b"mpv_initialize").map_err(|e| e.to_string())?;
        let set_option_string: Symbol<unsafe extern "C" fn(*mut c_void, *const c_char, *const c_char) -> c_int> =
            lib.get(b"mpv_set_option_string").map_err(|e| e.to_string())?;
        let set_property_string: Symbol<unsafe extern "C" fn(*mut c_void, *const c_char, *const c_char) -> c_int> =
            lib.get(b"mpv_set_property_string").map_err(|e| e.to_string())?;
        let get_property_string: Symbol<unsafe extern "C" fn(*mut c_void, *const c_char) -> *mut c_char> =
            lib.get(b"mpv_get_property_string").map_err(|e| e.to_string())?;
        let free: Symbol<unsafe extern "C" fn(*mut c_void)> =
            lib.get(b"mpv_free").map_err(|e| e.to_string())?;
        let command: Symbol<unsafe extern "C" fn(*mut c_void, *const *const c_char) -> c_int> =
            lib.get(b"mpv_command").map_err(|e| e.to_string())?;
        let wait_event: Symbol<unsafe extern "C" fn(*mut c_void, c_double) -> *const MpvEvent> =
            lib.get(b"mpv_wait_event").map_err(|e| e.to_string())?;
        let terminate_destroy: Symbol<unsafe extern "C" fn(*mut c_void)> =
            lib.get(b"mpv_terminate_destroy").map_err(|e| e.to_string())?;
        Ok(Self {
            initialize: *initialize,
            set_option_string: *set_option_string,
            set_property_string: *set_property_string,
            get_property_string: *get_property_string,
            free: *free,
            command: *command,
            wait_event: *wait_event,
            terminate_destroy: *terminate_destroy,
        })
    }
}

pub struct MpvHandle {
    _lib: Library,
    fns: MpvFnTable,
    ctx: *mut c_void,
}

unsafe impl Send for MpvHandle {}
unsafe impl Sync for MpvHandle {}

impl MpvHandle {
    pub fn create(
        wid: Option<isize>,
        hardware_decode: bool,
        audio_passthrough: bool,
        start_position_sec: Option<f64>,
    ) -> Result<Self, String> {
        let dll_path = locate_mpv_dll().ok_or_else(|| {
            "libmpv (mpv-2.dll) not found. Reinstall EIGHT Windows or run fetch-mpv.ps1.".to_string()
        })?;
        let backends = [
            ("gpu-next", "d3d11"),
            ("gpu", "d3d11"),
            ("gpu", "auto"),
            ("gpu", "opengl"),
        ];
        let mut last_err = String::new();
        for (vo_driver, gpu_api) in backends {
            match Self::create_with_vo(
                &dll_path,
                vo_driver,
                gpu_api,
                wid,
                hardware_decode,
                audio_passthrough,
                start_position_sec,
            ) {
                Ok(h) => return Ok(h),
                Err(e) => last_err = e,
            }
        }
        Err(last_err)
    }

    fn create_with_vo(
        dll_path: &PathBuf,
        vo_driver: &str,
        gpu_api: &str,
        wid: Option<isize>,
        hardware_decode: bool,
        audio_passthrough: bool,
        start_position_sec: Option<f64>,
    ) -> Result<Self, String> {
        let lib = unsafe { Library::new(dll_path) }
            .map_err(|e| format!("Failed to load libmpv DLL ({}): {e}", dll_path.display()))?;

        let fns = unsafe { MpvFnTable::load(&lib)? };
        let ctx = unsafe {
            let create_fn: Symbol<unsafe extern "C" fn() -> *mut c_void> =
                lib.get(b"mpv_create").map_err(|e| e.to_string())?;
            create_fn()
        };
        if ctx.is_null() {
            return Err("mpv_create returned null".into());
        }

        let handle = Self { _lib: lib, fns, ctx };
        if let Some(hwnd) = wid {
            handle.set_option("wid", &hwnd.to_string())?;
        }
        handle.set_option("vo", vo_driver)?;
        handle.set_option("gpu-api", gpu_api)?;
        handle.set_option("hwdec", if hardware_decode { "auto-safe" } else { "no" })?;
        handle.set_option("keep-open", "yes")?;
        handle.set_option("osc", "no")?;
        handle.set_option("input-default-bindings", "no")?;
        handle.set_option("input-vo-keyboard", "no")?;
        handle.set_option("ytdl", "no")?;
        handle.set_option("volume-max", "150")?;
        handle.set_option("network-timeout", "20")?;
        if audio_passthrough {
            handle.set_option("audio-spdif", "ac3,eac3,dts,truehd")?;
        }
        if let Some(start) = start_position_sec.filter(|&s| s.is_finite() && s > 1.0) {
            let _ = handle.set_option("start", &format!("+{start:.1}"));
        }

        let rc = unsafe { (handle.fns.initialize)(handle.ctx) };
        if rc < 0 {
            return Err(format!("mpv_initialize failed for vo={vo_driver} (code {rc})"));
        }
        Ok(handle)
    }

    pub fn set_option(&self, name: &str, val: &str) -> Result<(), String> {
        let c_name = CString::new(name).map_err(|e| e.to_string())?;
        let c_val = CString::new(val).map_err(|e| e.to_string())?;
        unsafe {
            let rc = (self.fns.set_option_string)(self.ctx, c_name.as_ptr(), c_val.as_ptr());
            if rc < 0 {
                return Err(format!("mpv_set_option_string({name}) failed (code {rc})"));
            }
        }
        Ok(())
    }

    pub fn set_property(&self, name: &str, val: &str) -> Result<(), String> {
        let c_name = CString::new(name).map_err(|e| e.to_string())?;
        let c_val = CString::new(val).map_err(|e| e.to_string())?;
        unsafe {
            let rc = (self.fns.set_property_string)(self.ctx, c_name.as_ptr(), c_val.as_ptr());
            if rc < 0 {
                return Err(format!("mpv_set_property_string({name}) failed (code {rc})"));
            }
        }
        Ok(())
    }

    pub fn get_property_string(&self, name: &str) -> Option<String> {
        let c_name = CString::new(name).ok()?;
        unsafe {
            let ptr = (self.fns.get_property_string)(self.ctx, c_name.as_ptr());
            if ptr.is_null() {
                return None;
            }
            let s = CStr::from_ptr(ptr).to_string_lossy().into_owned();
            (self.fns.free)(ptr as *mut c_void);
            Some(s)
        }
    }

    pub fn command(&self, args: &[&str]) -> Result<(), String> {
        let c_args: Vec<CString> = args
            .iter()
            .map(|a| CString::new(*a).map_err(|e| e.to_string()))
            .collect::<Result<_, _>>()?;
        let mut ptrs: Vec<*const c_char> = c_args.iter().map(|s| s.as_ptr()).collect();
        ptrs.push(ptr::null());
        unsafe {
            let rc = (self.fns.command)(self.ctx, ptrs.as_ptr());
            if rc < 0 {
                return Err(format!("mpv command failed (code {rc})"));
            }
        }
        Ok(())
    }

    pub fn wait_event_status(&self, timeout_sec: f64) -> (c_int, c_int) {
        unsafe {
            let ev = (self.fns.wait_event)(self.ctx, timeout_sec);
            if ev.is_null() {
                (MPV_EVENT_NONE, 0)
            } else {
                let ev_ref = &*ev;
                if ev_ref.event_id == MPV_EVENT_END_FILE && !ev_ref.data.is_null() {
                    let end_info = &*(ev_ref.data as *const MpvEventEndFile);
                    let code = if end_info.error < 0 {
                        end_info.error
                    } else if end_info.reason == MPV_END_FILE_REASON_ERROR {
                        -1
                    } else {
                        0
                    };
                    (ev_ref.event_id, code)
                } else {
                    (ev_ref.event_id, ev_ref.error)
                }
            }
        }
    }
}

impl Drop for MpvHandle {
    fn drop(&mut self) {
        unsafe {
            (self.fns.terminate_destroy)(self.ctx);
        }
    }
}
