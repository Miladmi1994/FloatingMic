use serde_json::Value;
use tao::{platform::windows::WindowExtWindows, window::Window};
use windows::Win32::{
    Foundation::{COLORREF, HWND, POINT, SIZE},
    Graphics::Gdi::*,
    UI::WindowsAndMessaging::*,
};

// Draw in the Android logo's 24-unit coordinate space. The one-pixel coverage
// band is premultiplied so neither black nor white leaks into transparent pixels.
fn pixel(x: f32, y: f32, n: f32, state: &str, light: bool) -> u32 {
    let coverage = |distance: f32| (0.5 - distance * n / 24.).clamp(0., 1.);
    let alpha = coverage((x - 12.).hypot(y - 12.) - 11.8);
    if alpha == 0. {
        return 0;
    }
    let line = |a: f32, b: f32, c: f32, d: f32| {
        let t = (((x - a) * (c - a) + (y - b) * (d - b)) / ((c - a).powi(2) + (d - b).powi(2)))
            .clamp(0., 1.);
        (x - a - t * (c - a)).hypot(y - b - t * (d - b)) - 0.78
    };
    let radius = (x - 12.).hypot(y - 12.);
    let distance = match state {
        "recording" => {
            ((x - 12.).abs() - 3.)
                .max(0.)
                .hypot(((y - 12.).abs() - 3.).max(0.))
                - 0.9
        }
        "done" => line(6., 12., 10., 16.).min(line(10., 16., 18., 8.)),
        "transcribing" => (radius - 5.).abs() - 0.9,
        "error" => line(8., 8., 16., 16.).min(line(8., 16., 16., 8.)),
        _ => {
            let arc = if y >= 11. {
                ((x - 12.).hypot(y - 11.) - 5.5).abs()
            } else {
                ((x - 12.).abs() - 5.5).hypot(y - 11.)
            };
            (arc - 0.78)
                .min(line(12., 16.5, 12., 19.))
                .min((x - 12.).hypot(y - y.clamp(7., 11.5)) - 2.65)
        }
    };
    let ink = coverage(distance);
    let (bg, fg) = match state {
        "recording" | "error" => ([209., 48., 58.], 255.),
        _ if light => ([249.; 3], 20.),
        _ => ([24.; 3], 255.),
    };
    let channel = |v: f32| ((v + (fg - v) * ink) * alpha).round() as u32;
    (((alpha * 255.).round() as u32) << 24)
        | (channel(bg[0]) << 16)
        | (channel(bg[1]) << 8)
        | channel(bg[2])
}

pub fn draw(win: &Window, s: &Value, state: &str, fade: f32) -> windows::core::Result<()> {
    let n = win.inner_size().width as i32;
    if !(1..=512).contains(&n) {
        return Ok(());
    }
    let mut info = BITMAPINFO::default();
    info.bmiHeader = BITMAPINFOHEADER {
        biSize: std::mem::size_of::<BITMAPINFOHEADER>() as u32,
        biWidth: n,
        biHeight: -n,
        biPlanes: 1,
        biBitCount: 32,
        biCompression: BI_RGB.0,
        ..Default::default()
    };
    let mut bits = std::ptr::null_mut();
    let light = s["theme"] == "island";
    let opacity = s["opacity"].as_f64().unwrap_or(95.) as f32 / 100.;
    let blend = BLENDFUNCTION {
        BlendOp: AC_SRC_OVER as u8,
        BlendFlags: 0,
        SourceConstantAlpha: (255. * opacity * fade).round() as u8,
        AlphaFormat: AC_SRC_ALPHA as u8,
    };
    unsafe {
        let bmp = CreateDIBSection(None, &info, DIB_RGB_COLORS, &mut bits, None, 0)?;
        let dc = CreateCompatibleDC(None);
        if dc.is_invalid() {
            let _ = DeleteObject(bmp.into());
            return Err(windows::core::Error::from_thread());
        }
        let old = SelectObject(dc, bmp.into());
        let coord = |i: i32| (i as f32 + 0.5) * 24. / n as f32;
        for (i, p) in std::slice::from_raw_parts_mut(bits.cast::<u32>(), (n * n) as usize)
            .iter_mut()
            .enumerate()
        {
            *p = pixel(
                coord(i as i32 % n),
                coord(i as i32 / n),
                n as f32,
                state,
                light,
            );
        }
        let result = UpdateLayeredWindow(
            HWND(win.hwnd() as _),
            None,
            None,
            Some(&SIZE { cx: n, cy: n }),
            Some(dc),
            Some(&POINT::default()),
            COLORREF(0),
            Some(&blend),
            ULW_ALPHA,
        );
        SelectObject(dc, old);
        let _ = DeleteDC(dc);
        let _ = DeleteObject(bmp.into());
        result
    }
}

#[test]
fn edges_are_transparent_and_premultiplied() {
    for n in [28, 34, 48, 72] {
        let mut partial = 0;
        for i in 0..n * n {
            let c = |p: i32| (p as f32 + 0.5) * 24. / n as f32;
            let p = pixel(c(i % n), c(i / n), n as f32, "idle", false);
            let a = p >> 24;
            if i == 0 {
                assert_eq!(p, 0)
            }
            if a > 0 && a < 255 {
                partial += 1;
                assert!((p & 255) <= a && (p & 255) <= 24)
            }
        }
        assert!(partial > n);
    }
}
