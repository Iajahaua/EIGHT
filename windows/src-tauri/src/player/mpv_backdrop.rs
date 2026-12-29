#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ViewportRect {
    pub x: i32,
    pub y: i32,
    pub width: i32,
    pub height: i32,
}

#[derive(Debug, Clone)]
pub struct BackdropSyncState {
    pub player_active: bool,
    pub main_minimized: bool,
    pub fullscreen: bool,
    pub outer_x: i32,
    pub outer_y: i32,
    pub outer_width: i32,
    pub outer_height: i32,
    pub titlebar_px: i32,
}

pub fn scaled_titlebar_px(scale_factor: f64) -> i32 {
    (32.0 * scale_factor.clamp(1.0, 4.0)).round() as i32
}

impl BackdropSyncState {
    pub fn compute_target_rect(&self) -> Option<ViewportRect> {
        if !self.player_active || self.main_minimized || self.outer_width <= 0 || self.outer_height <= 0 {
            return None;
        }
        let top_offset = if self.fullscreen { 0 } else { self.titlebar_px.max(0) };
        let height = (self.outer_height - top_offset).max(1);
        Some(ViewportRect {
            x: self.outer_x,
            y: self.outer_y + top_offset,
            width: self.outer_width,
            height,
        })
    }
}

#[cfg(target_os = "windows")]
pub mod win32 {
    use super::ViewportRect;
    use std::ffi::OsStr;
    use std::os::windows::ffi::OsStrExt;
    use windows::core::PCWSTR;
    use windows::Win32::Foundation::{HWND, LPARAM, LRESULT, WPARAM};
    use windows::Win32::Graphics::Gdi::{GetStockObject, BLACK_BRUSH, HBRUSH};
    use windows::Win32::UI::WindowsAndMessaging::{
        CreateWindowExW, DefWindowProcW, DestroyWindow, RegisterClassW, SetWindowPos, ShowWindow,
        SW_HIDE, SW_SHOWNOACTIVATE, SWP_NOACTIVATE, SWP_NOOWNERZORDER, WNDCLASSW, WS_CLIPSIBLINGS,
        WS_EX_NOACTIVATE, WS_EX_TOOLWINDOW, WS_POPUP,
    };

    unsafe extern "system" fn backdrop_wnd_proc(
        hwnd: HWND,
        msg: u32,
        wparam: WPARAM,
        lparam: LPARAM,
    ) -> LRESULT {
        DefWindowProcW(hwnd, msg, wparam, lparam)
    }

    pub struct MpvBackdropWindow {
        pub hwnd: isize,
    }

    impl MpvBackdropWindow {
        /// Must be called on the main Win32 GUI message-pump thread (`app.run_on_main_thread`).
        /// Intentionally unowned (`HWND::default()`) so Win32 allows `SetWindowPos(target, main_hwnd)`
        /// to keep the video surface strictly behind `main_window`'s transparent Glass HUD.
        pub fn create() -> Result<Self, String> {
            let class_name: Vec<u16> = OsStr::new("ByngeMpvBackdropClass")
                .encode_wide()
                .chain(std::iter::once(0))
                .collect();
            let title: Vec<u16> = OsStr::new("EIGHT Video Surface")
                .encode_wide()
                .chain(std::iter::once(0))
                .collect();

            unsafe {
                let wc = WNDCLASSW {
                    lpfnWndProc: Some(backdrop_wnd_proc),
                    hbrBackground: HBRUSH(GetStockObject(BLACK_BRUSH).0),
                    lpszClassName: PCWSTR(class_name.as_ptr()),
                    ..Default::default()
                };
                RegisterClassW(&wc);
                let hwnd = CreateWindowExW(
                    WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE,
                    PCWSTR(class_name.as_ptr()),
                    PCWSTR(title.as_ptr()),
                    WS_POPUP | WS_CLIPSIBLINGS,
                    0,
                    0,
                    1,
                    1,
                    HWND::default(),
                    None,
                    None,
                    None,
                )
                .map_err(|e| format!("Failed creating mpv_backdrop HWND: {e}"))?;
                let _ = ShowWindow(hwnd, SW_HIDE);
                Ok(Self { hwnd: hwnd.0 as isize })
            }
        }
    }

    pub fn sync_hwnd_behind(backdrop_hwnd: isize, main_hwnd: isize, rect: Option<ViewportRect>) {
        if backdrop_hwnd == 0 || main_hwnd == 0 {
            return;
        }
        unsafe {
            let target = HWND(backdrop_hwnd as *mut core::ffi::c_void);
            let insert_after = HWND(main_hwnd as *mut core::ffi::c_void);
            match rect {
                None => {
                    let _ = ShowWindow(target, SW_HIDE);
                }
                Some(r) => {
                    let _ = SetWindowPos(
                        target,
                        insert_after,
                        r.x,
                        r.y,
                        r.width,
                        r.height,
                        SWP_NOACTIVATE | SWP_NOOWNERZORDER,
                    );
                    let _ = ShowWindow(target, SW_SHOWNOACTIVATE);
                }
            }
        }
    }

    impl Drop for MpvBackdropWindow {
        fn drop(&mut self) {
            if self.hwnd != 0 {
                unsafe {
                    let _ = DestroyWindow(HWND(self.hwnd as *mut core::ffi::c_void));
                }
                self.hwnd = 0;
            }
        }
    }
}
