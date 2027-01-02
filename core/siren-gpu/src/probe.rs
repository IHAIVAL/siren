//! Vulkan opened, asked and closed again. What it finds are lines: "begin NAME" before each step and "NAME: what came" after.

use std::ffi::{CStr, c_void};
use std::io::Write;
use std::ptr::{null, null_mut};
use std::time::Instant;

use crate::vk::{self, Any, Said};
use crate::{middle_and_longest, ms};

const LIBRARY: &CStr = if cfg!(target_os = "android") {
    c"libvulkan.so"
} else {
    c"libvulkan.so.1"
};
/// What handing a picture drawn here to the app's own screen would need.
const WANTED: [&str; 4] = [
    "VK_ANDROID_external_memory_android_hardware_buffer",
    "VK_KHR_sampler_ycbcr_conversion",
    "VK_KHR_external_memory",
    "VK_KHR_swapchain",
];
/// Of those, what every driver of 1.1 has in it, listed by name or not.
const IN_1_1: [&str; 2] = ["VK_KHR_sampler_ycbcr_conversion", "VK_KHR_external_memory"];
const SIZES_MB: [u64; 3] = [1, 8, 32];
const TIMES: usize = 8;

/// Does one step between its two lines. Each line is one write, so it is in the file whatever comes after. (A line that
/// cannot be written changes nothing for the step.)
fn step<T>(out: &mut dyn Write, name: &str, what: impl FnOnce() -> Result<(T, String), String>) -> Option<T> {
    let _ = out.write_all(format!("begin {name}\n").as_bytes());
    let (got, said) = match what() {
        Ok((t, said)) => (Some(t), said),
        Err(why) => (None, format!("failed, {why}")),
    };
    let _ = out.write_all(format!("{name}: {said}\n").as_bytes());
    got
}

fn good(call: &str, said: Said) -> Result<(), String> {
    if said < 0 {
        Err(format!("{call} {said}"))
    } else {
        Ok(())
    }
}

fn text(bytes: &[u8]) -> String {
    let end = bytes.iter().position(|&b| b == 0).unwrap_or(bytes.len());
    String::from_utf8_lossy(&bytes[..end]).replace(['\n', '\r'], " ")
}

fn version(v: u32) -> String {
    format!("{}.{}.{}", v >> 22 & 0x7f, v >> 12 & 0x3ff, v & 0xfff)
}

/// The function `name` as the type it is called as here.
macro_rules! function {
    ($get:expr, $of:expr, $name:literal, $kind:ty) => {{
        // SAFETY: `$get` is vkGetInstanceProcAddr and `$of` null or a live instance, the name ends in a zero.
        let f: Option<Any> = unsafe { $get($of, $name.as_ptr()) };
        // SAFETY: Vulkan gives the function of that name, whose type `$kind` is (vk.rs).
        f.map(|f| unsafe { std::mem::transmute::<Any, $kind>(f) })
            .ok_or_else(|| format!("no {}", $name.to_string_lossy()))
    }};
}

/// An instance; gone with this.
struct Instance {
    it: vk::Instance,
    get: vk::GetInstanceProcAddr,
    destroy: vk::DestroyInstance,
}

impl Drop for Instance {
    fn drop(&mut self) {
        // SAFETY: made by vkCreateInstance, destroyed once, after the device made from it (`Opened`'s order of fields).
        unsafe { (self.destroy)(self.it, null()) };
    }
}

/// A device; gone with this.
struct Device {
    it: vk::Device,
    destroy: vk::DestroyDevice,
}

impl Drop for Device {
    fn drop(&mut self) {
        // SAFETY: made by vkCreateDevice, destroyed once; nothing was ever given to its queue and all its memory is freed.
        unsafe { (self.destroy)(self.it, null()) };
    }
}

/// Vulkan open: its device, and what its memory is asked for with.
pub struct Opened {
    // (dropped in this order)
    device: Device,
    instance: Instance,
    allocate: vk::Allocate,
    free: vk::Free,
    memory_type: u32,
}

/// Opens Vulkan up to a device with one queue; `None` where a step failed, which its line says.
pub fn open(out: &mut dyn Write) -> Option<Opened> {
    let from = Instant::now();
    let get = step(out, "library", || {
        let t = Instant::now();
        // SAFETY: a name that ends in a zero; the library stays loaded.
        let lib = unsafe { vk::dlopen(LIBRARY.as_ptr(), vk::RTLD_NOW) };
        if lib.is_null() {
            return Err("not on this system".to_owned());
        }
        // SAFETY: `lib` is open, the name ends in a zero.
        let f: *mut c_void = unsafe { vk::dlsym(lib, c"vkGetInstanceProcAddr".as_ptr()) };
        if f.is_null() {
            return Err("no vkGetInstanceProcAddr".to_owned());
        }
        // SAFETY: not null, and the loader's function of that name has this type.
        let f = unsafe { std::mem::transmute::<*mut c_void, vk::GetInstanceProcAddr>(f) };
        Ok((f, format!("{} ms", ms(t.elapsed().as_nanos()))))
    })?;
    let instance = step(out, "instance", || {
        let t = Instant::now();
        let create = function!(get, null_mut(), c"vkCreateInstance", vk::CreateInstance)?;
        let app = vk::ApplicationInfo {
            kind: vk::TYPE_APPLICATION,
            next: null(),
            name: c"Siren".as_ptr(),
            version: 1,
            engine: null(),
            engine_version: 0,
            api: vk::API_1_1,
        };
        let info = vk::InstanceInfo {
            kind: vk::TYPE_INSTANCE,
            next: null(),
            flags: 0,
            application: &raw const app,
            layers: 0,
            layer_names: null(),
            extensions: 0,
            extension_names: null(),
        };
        let mut it = null_mut();
        // SAFETY: both structs are whole and outlive the call, `it` is written to.
        good("vkCreateInstance", unsafe {
            create(&raw const info, null(), &raw mut it)
        })?;
        let destroy = function!(get, it, c"vkDestroyInstance", vk::DestroyInstance)?;
        Ok((
            Instance { it, get, destroy },
            format!("{} ms", ms(t.elapsed().as_nanos())),
        ))
    })?;
    let (physical, api) = step(out, "driver", || driver(&instance))?;
    step(out, "extensions", || {
        extensions(&instance, physical, api).map(|s| ((), s))
    });
    let opened = step(out, "device", || device(instance, physical))?;
    step(out, "open in all", || {
        Ok(((), format!("{} ms", ms(from.elapsed().as_nanos()))))
    });
    Some(opened)
}

/// The phone's first graphics chip, and what its driver says it is.
fn driver(i: &Instance) -> Result<((vk::Physical, u32), String), String> {
    let list = function!(i.get, i.it, c"vkEnumeratePhysicalDevices", vk::EnumeratePhysical)?;
    let properties = function!(i.get, i.it, c"vkGetPhysicalDeviceProperties", vk::GetProperties)?;
    let mut all = [null_mut(); 8];
    let mut n = 8u32;
    // SAFETY: a live instance, and room for the `n` it is told of.
    good("vkEnumeratePhysicalDevices", unsafe {
        list(i.it, &raw mut n, all.as_mut_ptr())
    })?;
    if n == 0 || all[0].is_null() {
        return Err("no graphics chip".to_owned());
    }
    let mut p = vk::Properties {
        api: 0,
        driver: 0,
        vendor: 0,
        device: 0,
        device_type: 0,
        name: [0; 256],
        rest: [0; 748],
    };
    // SAFETY: a chip of this instance; `p` is as large as the struct asked for.
    unsafe { properties(all[0], &raw mut p) };
    let said = format!(
        "{}, Vulkan {}, driver {} ({:#x}), maker {:#x}, chip {:#x}",
        text(&p.name),
        version(p.api),
        version(p.driver),
        p.driver,
        p.vendor,
        p.device
    );
    Ok(((all[0], p.api), said))
}

fn extensions(i: &Instance, physical: vk::Physical, api: u32) -> Result<String, String> {
    let list = function!(
        i.get,
        i.it,
        c"vkEnumerateDeviceExtensionProperties",
        vk::EnumerateExtensions
    )?;
    let mut n = 0u32;
    // SAFETY: a chip of this instance; with no list to write to, only their number is asked for.
    good("vkEnumerateDeviceExtensionProperties", unsafe {
        list(physical, null(), &raw mut n, null_mut())
    })?;
    let mut all = vec![
        vk::Extension {
            name: [0; 256],
            version: 0
        };
        n as usize
    ];
    // SAFETY: as before, and room for the `n` it is told of.
    let said = unsafe { list(physical, null(), &raw mut n, all.as_mut_ptr()) };
    good("vkEnumerateDeviceExtensionProperties", said)?;
    all.truncate(n as usize);
    let has: Vec<String> = all.iter().map(|e| text(&e.name)).collect();
    let told = WANTED.map(|w| {
        let word = if has.iter().any(|h| h == w) {
            "yes"
        } else if IN_1_1.contains(&w) && api >= vk::API_1_1 {
            "in 1.1"
        } else {
            "NO"
        };
        format!("{} {word}", w.trim_start_matches("VK_"))
    });
    Ok(format!(
        "{} in all{}; {}",
        has.len(),
        if said == vk::INCOMPLETE { " (not all told)" } else { "" },
        told.join(", ")
    ))
}

fn device(instance: Instance, physical: vk::Physical) -> Result<(Opened, String), String> {
    let t = Instant::now();
    let families = function!(
        instance.get,
        instance.it,
        c"vkGetPhysicalDeviceQueueFamilyProperties",
        vk::GetQueueFamilies
    )?;
    let memory = function!(
        instance.get,
        instance.it,
        c"vkGetPhysicalDeviceMemoryProperties",
        vk::GetMemoryProperties
    )?;
    let create = function!(instance.get, instance.it, c"vkCreateDevice", vk::CreateDevice)?;
    // (found before there is a device, so that one made can always be destroyed again)
    let destroy = function!(instance.get, instance.it, c"vkDestroyDevice", vk::DestroyDevice)?;
    let allocate = function!(instance.get, instance.it, c"vkAllocateMemory", vk::Allocate)?;
    let free = function!(instance.get, instance.it, c"vkFreeMemory", vk::Free)?;
    let mut list = [vk::QueueFamily::default(); 16];
    let mut n = 16u32;
    // SAFETY: a chip of this instance, and room for the `n` it is told of.
    unsafe { families(physical, &raw mut n, list.as_mut_ptr()) };
    let family = list
        .iter()
        .take(n as usize)
        .position(|f| f.count > 0 && f.flags & vk::QUEUE_GRAPHICS != 0)
        .ok_or("no queue that draws")?;
    let mut m = vk::MemoryProperties::default();
    // SAFETY: a chip of this instance; `m` is the struct asked for.
    unsafe { memory(physical, &raw mut m) };
    let memory_type = m
        .type_list
        .iter()
        .take(m.types as usize)
        .position(|t| t.flags & vk::MEMORY_DEVICE_LOCAL != 0 && t.flags & vk::MEMORY_LAZY_OR_PROTECTED == 0)
        .ok_or("no memory of its own")?;
    let priority = 1f32;
    let queue = vk::QueueInfo {
        kind: vk::TYPE_QUEUE,
        next: null(),
        flags: 0,
        family: u32::try_from(family).unwrap_or(0),
        count: 1,
        priorities: &raw const priority,
    };
    let info = vk::DeviceInfo {
        kind: vk::TYPE_DEVICE,
        next: null(),
        flags: 0,
        queues: 1,
        queue_infos: &raw const queue,
        layers: 0,
        layer_names: null(),
        extensions: 0,
        extension_names: null(),
        features: null(),
    };
    let mut it = null_mut();
    // SAFETY: a chip of this instance; the structs are whole and outlive the call, `it` is written to.
    good("vkCreateDevice", unsafe {
        create(physical, &raw const info, null(), &raw mut it)
    })?;
    let opened = Opened {
        device: Device { it, destroy },
        instance,
        allocate,
        free,
        memory_type: u32::try_from(memory_type).unwrap_or(0),
    };
    Ok((opened, format!("{} ms", ms(t.elapsed().as_nanos()))))
}

impl Opened {
    /// Memory asked for and given back, one piece at a time: how long the driver takes for it.
    pub fn allocate(&self, out: &mut dyn Write) {
        for mb in SIZES_MB {
            step(out, &format!("allocate {mb} MB x{TIMES}"), || {
                let (mut took, mut freed) = ([0u128; TIMES], [0u128; TIMES]);
                let info = vk::AllocateInfo {
                    kind: vk::TYPE_ALLOCATE,
                    next: null(),
                    size: mb << 20,
                    memory_type: self.memory_type,
                };
                let first = self.pieces(&info, &mut took, &mut freed)?;
                Ok((
                    (),
                    format!(
                        "{} (the first {}), freed in {}",
                        middle_and_longest(&mut took),
                        ms(first),
                        middle_and_longest(&mut freed)
                    ),
                ))
            });
        }
    }

    fn pieces(&self, info: &vk::AllocateInfo, took: &mut [u128], freed: &mut [u128]) -> Result<u128, String> {
        for (a, f) in took.iter_mut().zip(freed.iter_mut()) {
            let mut m: vk::Memory = 0;
            let t = Instant::now();
            // SAFETY: a live device and a memory type it has; `info` outlives the call, `m` is written to.
            good("vkAllocateMemory", unsafe {
                (self.allocate)(self.device.it, info, null(), &raw mut m)
            })?;
            *a = t.elapsed().as_nanos();
            let t = Instant::now();
            // SAFETY: allocated just now from this device, used by nothing, freed once.
            unsafe { (self.free)(self.device.it, m, null()) };
            *f = t.elapsed().as_nanos();
        }
        Ok(took.first().copied().unwrap_or(0))
    }

    pub fn close(self, out: &mut dyn Write) {
        step(out, "close", || {
            let t = Instant::now();
            let Opened { device, instance, .. } = self;
            drop(device);
            drop(instance);
            Ok(((), format!("{} ms", ms(t.elapsed().as_nanos()))))
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// On a computer with a Vulkan driver (Mesa's llvmpipe will do) the whole way, twice; on one without, a line that says so.
    #[test]
    fn opened_asked_and_closed() {
        for _ in 0..2 {
            let mut out = Vec::new();
            let opened = open(&mut out);
            let there = opened.is_some();
            if let Some(o) = opened {
                o.allocate(&mut out);
                o.close(&mut out);
            }
            let said = String::from_utf8(out).unwrap();
            println!("{said}");
            let lines: Vec<&str> = said.lines().collect();
            // every step has its two lines, one after the other
            for two in lines.chunks(2) {
                let name = two[0].strip_prefix("begin ").unwrap();
                assert!(two[1].starts_with(&format!("{name}: ")), "{said}");
            }
            if there {
                assert!(!said.contains("failed"), "{said}");
                let names: Vec<&str> = lines.iter().filter_map(|l| l.strip_prefix("begin ")).collect();
                let all = [
                    "library",
                    "instance",
                    "driver",
                    "extensions",
                    "device",
                    "open in all",
                    "allocate 1 MB x8",
                    "allocate 8 MB x8",
                    "allocate 32 MB x8",
                    "close",
                ];
                assert_eq!(names, all);
            } else {
                assert!(lines.last().unwrap().contains(": failed, "), "{said}");
            }
        }
    }

    #[test]
    fn a_step_that_fails_says_why() {
        let mut out = Vec::new();
        assert!(
            step(&mut out, "device", || good("vkCreateDevice", -3)
                .map(|()| ((), String::new())))
            .is_none()
        );
        assert_eq!(out, b"begin device\ndevice: failed, vkCreateDevice -3\n");
        assert_eq!(text(b"Adreno (TM)\n750\0rest"), "Adreno (TM) 750");
        assert_eq!(version(vk::API_1_1 | 128), "1.1.128");
    }
}
