//! The little of Vulkan's C interface the probe calls, written from the specification (`vulkan_core.h`): no library for it.

use std::ffi::{c_char, c_void};

pub type Instance = *mut c_void;
pub type Physical = *mut c_void;
pub type Device = *mut c_void;
/// (not dispatchable: 64 bits on every machine)
pub type Memory = u64;
/// `VkResult`: 0 is success, below it an error.
pub type Said = i32;
/// Any function, as it is looked up by name.
pub type Any = unsafe extern "system" fn();

pub const INCOMPLETE: Said = 5;
pub const API_1_1: u32 = 1 << 22 | 1 << 12;

pub const MEMORY_DEVICE_LOCAL: u32 = 1;
/// (memory the phone may give only once it is drawn to, and memory for protected pictures: not what pictures are kept in)
pub const MEMORY_LAZY_OR_PROTECTED: u32 = 0x10 | 0x20;
pub const QUEUE_GRAPHICS: u32 = 1;

pub const TYPE_APPLICATION: i32 = 0;
pub const TYPE_INSTANCE: i32 = 1;
pub const TYPE_QUEUE: i32 = 2;
pub const TYPE_DEVICE: i32 = 3;
pub const TYPE_ALLOCATE: i32 = 5;

#[repr(C)]
pub struct ApplicationInfo {
    pub kind: i32,
    pub next: *const c_void,
    pub name: *const c_char,
    pub version: u32,
    pub engine: *const c_char,
    pub engine_version: u32,
    pub api: u32,
}

#[repr(C)]
pub struct InstanceInfo {
    pub kind: i32,
    pub next: *const c_void,
    pub flags: u32,
    pub application: *const ApplicationInfo,
    pub layers: u32,
    pub layer_names: *const *const c_char,
    pub extensions: u32,
    pub extension_names: *const *const c_char,
}

#[repr(C)]
pub struct QueueInfo {
    pub kind: i32,
    pub next: *const c_void,
    pub flags: u32,
    pub family: u32,
    pub count: u32,
    pub priorities: *const f32,
}

#[repr(C)]
pub struct DeviceInfo {
    pub kind: i32,
    pub next: *const c_void,
    pub flags: u32,
    pub queues: u32,
    pub queue_infos: *const QueueInfo,
    pub layers: u32,
    pub layer_names: *const *const c_char,
    pub extensions: u32,
    pub extension_names: *const *const c_char,
    pub features: *const c_void,
}

#[repr(C)]
pub struct AllocateInfo {
    pub kind: i32,
    pub next: *const c_void,
    pub size: u64,
    pub memory_type: u32,
}

/// `VkPhysicalDeviceProperties`: its first fields, and room for the rest (824 bytes in all), which is not looked at.
#[repr(C, align(8))]
pub struct Properties {
    pub api: u32,
    pub driver: u32,
    pub vendor: u32,
    pub device: u32,
    pub device_type: i32,
    pub name: [u8; 256],
    pub rest: [u8; 748],
}

#[repr(C)]
#[derive(Clone, Copy, Default)]
pub struct QueueFamily {
    pub flags: u32,
    pub count: u32,
    pub timestamp_bits: u32,
    pub granularity: [u32; 3],
}

#[repr(C)]
#[derive(Clone, Copy)]
pub struct Extension {
    pub name: [u8; 256],
    pub version: u32,
}

#[repr(C)]
#[derive(Clone, Copy, Default)]
pub struct MemoryType {
    pub flags: u32,
    pub heap: u32,
}

#[repr(C)]
#[derive(Clone, Copy, Default)]
pub struct MemoryHeap {
    pub size: u64,
    pub flags: u32,
}

#[repr(C)]
#[derive(Default)]
pub struct MemoryProperties {
    pub types: u32,
    pub type_list: [MemoryType; 32],
    pub heaps: u32,
    pub heap_list: [MemoryHeap; 16],
}

pub type GetInstanceProcAddr = unsafe extern "system" fn(Instance, *const c_char) -> Option<Any>;
pub type CreateInstance = unsafe extern "system" fn(*const InstanceInfo, *const c_void, *mut Instance) -> Said;
pub type DestroyInstance = unsafe extern "system" fn(Instance, *const c_void);
pub type EnumeratePhysical = unsafe extern "system" fn(Instance, *mut u32, *mut Physical) -> Said;
pub type GetProperties = unsafe extern "system" fn(Physical, *mut Properties);
pub type GetQueueFamilies = unsafe extern "system" fn(Physical, *mut u32, *mut QueueFamily);
pub type GetMemoryProperties = unsafe extern "system" fn(Physical, *mut MemoryProperties);
pub type EnumerateExtensions = unsafe extern "system" fn(Physical, *const c_char, *mut u32, *mut Extension) -> Said;
pub type CreateDevice = unsafe extern "system" fn(Physical, *const DeviceInfo, *const c_void, *mut Device) -> Said;
pub type DestroyDevice = unsafe extern "system" fn(Device, *const c_void);
pub type Allocate = unsafe extern "system" fn(Device, *const AllocateInfo, *const c_void, *mut Memory) -> Said;
pub type Free = unsafe extern "system" fn(Device, Memory, *const c_void);

// (both are in the C library every program here is linked with)
unsafe extern "C" {
    pub fn dlopen(name: *const c_char, flags: i32) -> *mut c_void;
    pub fn dlsym(library: *mut c_void, name: *const c_char) -> *mut c_void;
}
pub const RTLD_NOW: i32 = 2;

#[cfg(all(test, target_pointer_width = "64"))]
mod tests {
    use super::*;
    use std::mem::size_of;

    /// The sizes a C compiler gives them: one field too few and a driver writes past the end.
    #[test]
    fn as_large_as_in_c() {
        assert_eq!(size_of::<ApplicationInfo>(), 48);
        assert_eq!(size_of::<InstanceInfo>(), 64);
        assert_eq!(size_of::<QueueInfo>(), 40);
        assert_eq!(size_of::<DeviceInfo>(), 72);
        assert_eq!(size_of::<AllocateInfo>(), 32);
        assert!(size_of::<Properties>() >= 824);
        assert_eq!(size_of::<QueueFamily>(), 24);
        assert_eq!(size_of::<Extension>(), 260);
        assert_eq!(size_of::<MemoryProperties>(), 520);
    }
}
