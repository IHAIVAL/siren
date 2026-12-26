// The launcher (docs/SOLOIST_PHONE_PLAN.md 10.3 가): starts a Linux program inside an Android app without exec'ing a
// file from the app's data folder, which Android refuses. It does by hand what the kernel does for a program with an
// interpreter: maps the program, maps glibc's loader, builds the first stack and jumps into the loader.
//
// It is a static program without any libc (only system calls), so Android's own linker never runs in this process and
// the same file runs on Android and on Linux. The program it started finds this file behind /proc/self/exe; when it
// starts itself again (Soloist's crash reporter), the settings are still in the environment and the same happens again.
//
// Settings, all from the environment:
//   SLR_PROG     the program
//   SLR_LDSO     glibc's loader
//   SLR_HOW      file | memfd | auto (default): map the program from its own file, or from a memory file
//   SLR_X_NAME   becomes NAME in the program's environment only (LD_LIBRARY_PATH and the like)
// What it has to say goes to standard error, one line each, after "slr: ".
//
// Written from the ELF and System V ABI documents and Linux's own; no code of another project.
#define _GNU_SOURCE
#include <elf.h>
#include <asm/unistd.h>
#include <fcntl.h>
#include <signal.h>
#include <stddef.h>
#include <stdint.h>
#include <sys/mman.h>
#include <ucontext.h>

typedef unsigned long ul;

#ifndef SYS_SECCOMP_CODE
#define SYS_SECCOMP_CODE 1 // si_code of a SIGSYS that a seccomp filter sent
#endif
#define E_NOSYS 38
#define E_INVAL 22
#define E_NOEXEC 8

#if defined(__aarch64__)
#define MACHINE EM_AARCH64
static inline long sc(long n, long a, long b, long c, long d, long e, long f) {
    register long x8 asm("x8") = n;
    register long x0 asm("x0") = a;
    register long x1 asm("x1") = b;
    register long x2 asm("x2") = c;
    register long x3 asm("x3") = d;
    register long x4 asm("x4") = e;
    register long x5 asm("x5") = f;
    asm volatile("svc #0" : "+r"(x0) : "r"(x8), "r"(x1), "r"(x2), "r"(x3), "r"(x4), "r"(x5) : "memory", "cc");
    return x0;
}
asm(".globl _start\n.type _start,%function\n_start:\n"
    "  mov x29, #0\n  mov x30, #0\n  mov x0, sp\n  bl begin\n  brk #0\n");
__attribute__((noreturn)) static void jump(ul sp, ul entry) {
    asm volatile("mov sp, %0\n  mov x0, #0\n  mov x29, #0\n  mov x30, #0\n  br %1" : : "r"(sp), "r"(entry) : "x0", "memory");
    __builtin_unreachable();
}
#define REG_RESULT(uc) (uc)->uc_mcontext.regs[0]
#define REG_ARG(uc, i) (uc)->uc_mcontext.regs[i]
#define RESTORER 0
#elif defined(__x86_64__) // for the Android emulator only (tests); the APK people get is arm64
#define MACHINE EM_X86_64
static inline long sc(long n, long a, long b, long c, long d, long e, long f) {
    register long r10 asm("r10") = d;
    register long r8 asm("r8") = e;
    register long r9 asm("r9") = f;
    long r;
    asm volatile("syscall" : "=a"(r) : "a"(n), "D"(a), "S"(b), "d"(c), "r"(r10), "r"(r8), "r"(r9) : "rcx", "r11", "memory", "cc");
    return r;
}
asm(".globl _start\n.type _start,@function\n_start:\n"
    "  xor %ebp, %ebp\n  mov %rsp, %rdi\n  and $-16, %rsp\n  call begin\n  ud2\n"
    ".type restorer,@function\nrestorer:\n  mov $15, %eax\n  syscall\n");
extern void restorer(void) __attribute__((visibility("hidden")));
__attribute__((noreturn)) static void jump(ul sp, ul entry) {
    asm volatile("mov %0, %%rsp\n  xor %%edx, %%edx\n  xor %%ebp, %%ebp\n  jmp *%1" : : "r"(sp), "a"(entry) : "rdx", "memory");
    __builtin_unreachable();
}
#define REG_RESULT(uc) (uc)->uc_mcontext.gregs[REG_RAX]
static const int arg_reg[4] = {REG_RDI, REG_RSI, REG_RDX, REG_R10};
#define REG_ARG(uc, i) (uc)->uc_mcontext.gregs[arg_reg[i]]
#define RESTORER 0x04000000UL
#else
#error "arm64 (and x86_64 for tests) only"
#endif

// (the compiler may turn a loop or a struct copy into a call to these)
void *memset(void *d, int v, size_t n) {
    for (char *p = d; n--;) *p++ = (char)v;
    return d;
}
void *memcpy(void *d, const void *s, size_t n) {
    char *p = d;
    for (const char *q = s; n--;) *p++ = *q++;
    return d;
}

static size_t len(const char *s) {
    size_t n = 0;
    while (s[n]) n++;
    return n;
}
static int begins(const char *s, const char *with) {
    while (*with) if (*s++ != *with++) return 0;
    return 1;
}
static int ends(const char *s, const char *with) {
    size_t a = len(s), b = len(with);
    return a >= b && begins(s + a - b, with);
}

// one line in one write, so that lines of several threads do not mix; async-signal-safe
struct line {
    char b[240];
    size_t n;
};
static void put(struct line *l, const char *s) {
    while (*s && l->n < sizeof l->b - 1) l->b[l->n++] = *s++;
}
static void num(struct line *l, long v) {
    char t[24];
    int i = 0;
    ul u = v < 0 ? -(ul)v : (ul)v;
    if (v < 0) put(l, "-");
    do t[i++] = (char)('0' + u % 10); while (u /= 10);
    while (i && l->n < sizeof l->b - 1) l->b[l->n++] = t[--i];
}
static void say(struct line *l) {
    l->b[l->n++] = '\n';
    sc(__NR_write, 2, (long)l->b, (long)l->n, 0, 0, 0);
}
__attribute__((noreturn)) static void quit(int code) {
    for (;;) sc(__NR_exit_group, code, 0, 0, 0, 0, 0);
}

// --- system calls the app sandbox answers with SIGSYS ---------------------------------------------------------------

static unsigned char seen[1024];

#if defined(__x86_64__)
// x86 has two calls for some things, and glibc there uses the old one, which ARM never had and Android's apps may not
// make: the new one in its place
static long newer(int nr, long a, long b, long c, long d) {
    switch (nr) {
        case __NR_access: return sc(__NR_faccessat, AT_FDCWD, a, b, 0, 0, 0);
        case __NR_mkdir: return sc(__NR_mkdirat, AT_FDCWD, a, b, 0, 0, 0);
        case __NR_rmdir: return sc(__NR_unlinkat, AT_FDCWD, a, AT_REMOVEDIR, 0, 0, 0);
        case __NR_unlink: return sc(__NR_unlinkat, AT_FDCWD, a, 0, 0, 0, 0);
        case __NR_rename: return sc(__NR_renameat, AT_FDCWD, a, AT_FDCWD, b, 0, 0);
        case __NR_readlink: return sc(__NR_readlinkat, AT_FDCWD, a, b, c, 0, 0);
        case __NR_chmod: return sc(__NR_fchmodat, AT_FDCWD, a, b, 0, 0, 0);
        case __NR_dup2: return a == b ? a : sc(__NR_dup3, a, b, 0, 0, 0, 0);
        case __NR_epoll_wait: return sc(__NR_epoll_pwait, a, b, c, d, 0, 8);
        case __NR_poll: {
            long t[2] = {(int)c / 1000, (int)c % 1000 * 1000000L};
            return sc(__NR_ppoll, a, b, (int)c < 0 ? 0 : (long)t, 0, 8, 0);
        }
    }
    return -E_NOSYS;
}
#endif

static void on_sys(int sig, siginfo_t *si, void *ctx) {
    (void)sig;
    if (si->si_code != SYS_SECCOMP_CODE) return;
    ucontext_t *uc = ctx;
    int nr = si->si_syscall;
    if (nr == __NR_accept) // the sandbox has accept4 only, which does the same with one more argument
        REG_RESULT(uc) = (ul)sc(__NR_accept4, (long)REG_ARG(uc, 0), (long)REG_ARG(uc, 1), (long)REG_ARG(uc, 2), 0, 0, 0);
    else
#if defined(__x86_64__)
        REG_RESULT(uc) = newer(nr, REG_ARG(uc, 0), REG_ARG(uc, 1), REG_ARG(uc, 2), REG_ARG(uc, 3));
#else
        REG_RESULT(uc) = (ul)-E_NOSYS;
#endif
    if (nr >= 0 && nr < (int)sizeof seen && !__atomic_exchange_n(&seen[nr], 1, __ATOMIC_RELAXED)) {
        struct line l = {.n = 0};
        put(&l, "slr: blocked ");
        num(&l, nr);
        say(&l);
    }
}

struct kaction { // the kernel's own struct, not libc's
    void *handler;
    ul flags;
    void *restorer;
    uint64_t mask;
};

static void signals(void) {
    for (int s = 1; s <= 64; s++) {
        if (s == SIGKILL || s == SIGSTOP) continue;
        struct kaction a = {.handler = 0};
        if (s == SIGSYS) {
            a.handler = (void *)on_sys;
            // (not deferred: a second blocked call inside must not kill)
            a.flags = SA_SIGINFO | SA_RESTART | SA_NODEFER | RESTORER;
#if defined(__x86_64__)
            a.restorer = (void *)restorer;
#endif
        }
        sc(__NR_rt_sigaction, s, (long)&a, 0, 8, 0, 0);
    }
    uint64_t none = 0; // (an app's children start with some signals blocked)
    sc(__NR_rt_sigprocmask, SIG_SETMASK, (long)&none, 0, 8, 0, 0);
}

// --- mapping an ELF file --------------------------------------------------------------------------------------------

struct image {
    ul bias, entry, phdr, phnum;
};

static ul page = 4096;
#define DOWN(x) ((ul)(x) & ~(page - 1))
#define UP(x) DOWN((ul)(x) + page - 1)
#define BAD(r) ((ul)(r) > (ul)-4096)

static int fail(struct line *l, const char *step, long err) {
    put(l, " ");
    put(l, step);
    put(l, " errno ");
    num(l, -err);
    return 0;
}

// fd stays open: mappings do not need it, the caller closes it
static int map_elf(int fd, struct image *im, struct line *why) {
    static union {
        Elf64_Ehdr h;
        char b[4096];
    } head;
    long got = sc(__NR_pread64, fd, (long)head.b, sizeof head.b, 0, 0, 0);
    if (got < (long)sizeof(Elf64_Ehdr)) return fail(why, "read", got < 0 ? got : -E_NOEXEC);
    Elf64_Ehdr *h = &head.h;
    if (h->e_ident[0] != 0x7f || h->e_ident[1] != 'E' || h->e_ident[2] != 'L' || h->e_ident[3] != 'F' ||
        h->e_ident[4] != ELFCLASS64 || h->e_machine != MACHINE || (h->e_type != ET_DYN && h->e_type != ET_EXEC) ||
        h->e_phentsize != sizeof(Elf64_Phdr) || h->e_phoff + (ul)h->e_phnum * sizeof(Elf64_Phdr) > (ul)got)
        return fail(why, "header", -E_NOEXEC);
    Elf64_Phdr *ph = (Elf64_Phdr *)(head.b + h->e_phoff);
    ul lo = ~0UL, hi = 0, align = page;
    for (int i = 0; i < h->e_phnum; i++) {
        if (ph[i].p_type != PT_LOAD) continue;
        if (DOWN(ph[i].p_vaddr) < lo) lo = DOWN(ph[i].p_vaddr);
        if (UP(ph[i].p_vaddr + ph[i].p_memsz) > hi) hi = UP(ph[i].p_vaddr + ph[i].p_memsz);
        if (ph[i].p_align > align) align = ph[i].p_align;
        if ((ph[i].p_vaddr - ph[i].p_offset) & (page - 1)) return fail(why, "page-size", -E_INVAL);
    }
    if (hi <= lo) return fail(why, "no-segment", -E_NOEXEC);

    // the whole range first, so that nothing else can come between the segments
    ul span = hi - lo, base;
    if (h->e_type == ET_DYN) {
        ul room = span + align;
        long r = sc(__NR_mmap, 0, (long)room, PROT_NONE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE, -1, 0);
        if (BAD(r)) return fail(why, "reserve", r);
        base = ((ul)r + align - 1) & ~(align - 1);
        if (base > (ul)r) sc(__NR_munmap, r, (long)(base - (ul)r), 0, 0, 0, 0);
        if ((ul)r + room > base + span) sc(__NR_munmap, (long)(base + span), (long)((ul)r + room - base - span), 0, 0, 0, 0);
        im->bias = base - lo;
    } else {
        long r = sc(__NR_mmap, (long)lo, (long)span, PROT_NONE,
                    MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE | MAP_FIXED_NOREPLACE, -1, 0);
        if (BAD(r)) return fail(why, "reserve", r);
        base = lo;
        im->bias = 0;
    }

    im->phdr = 0;
    for (int i = 0; i < h->e_phnum; i++) {
        if (ph[i].p_type != PT_LOAD || !ph[i].p_memsz) continue;
        ul at = im->bias + ph[i].p_vaddr, file_end = at + ph[i].p_filesz, end = at + ph[i].p_memsz;
        int prot = (ph[i].p_flags & PF_R ? PROT_READ : 0) | (ph[i].p_flags & PF_W ? PROT_WRITE : 0) |
                   (ph[i].p_flags & PF_X ? PROT_EXEC : 0);
        long r;
        if (ph[i].p_filesz) {
            r = sc(__NR_mmap, (long)DOWN(at), (long)(UP(file_end) - DOWN(at)), prot, MAP_PRIVATE | MAP_FIXED, fd,
                   (long)DOWN(ph[i].p_offset));
            if (BAD(r)) {
                sc(__NR_munmap, (long)base, (long)span, 0, 0, 0, 0);
                return fail(why, prot & PROT_EXEC ? "map-code" : "map-data", r);
            }
        }
        if (end > file_end) { // memory the file does not have: zeros
            ul from = ph[i].p_filesz ? UP(file_end) : DOWN(at);
            if (ph[i].p_filesz && (prot & PROT_WRITE)) memset((void *)file_end, 0, from - file_end);
            if (UP(end) > from) {
                r = sc(__NR_mmap, (long)from, (long)(UP(end) - from), prot, MAP_PRIVATE | MAP_FIXED | MAP_ANONYMOUS, -1, 0);
                if (BAD(r)) {
                    sc(__NR_munmap, (long)base, (long)span, 0, 0, 0, 0);
                    return fail(why, "map-zero", r);
                }
            }
        }
        if (h->e_phoff >= ph[i].p_offset && h->e_phoff < ph[i].p_offset + ph[i].p_filesz)
            im->phdr = im->bias + ph[i].p_vaddr + (h->e_phoff - ph[i].p_offset);
    }
    im->entry = im->bias + h->e_entry;
    im->phnum = h->e_phnum;
    return 1;
}

// the file's bytes in a memory file. It is mapped from the descriptor we hold and never opened again by a path:
// Android 17 refuses that
static long to_memory(int fd, struct line *why) {
    static char buf[1 << 16];
    long m = sc(__NR_memfd_create, (long)"soloist", 1 /* MFD_CLOEXEC */, 0, 0, 0, 0);
    if (BAD(m)) return fail(why, "memfd", m), -1;
    for (long at = 0;;) {
        long n = sc(__NR_pread64, fd, (long)buf, sizeof buf, at, 0, 0);
        if (n == 0) return m;
        if (n < 0) return fail(why, "copy", n), -1;
        for (long w = 0; w < n;) {
            long k = sc(__NR_write, (int)m, (long)(buf + w), n - w, 0, 0, 0);
            if (k <= 0) return fail(why, "copy", k), -1;
            w += k;
        }
        at += n;
    }
}

static int load(const char *path, const char *how, const char *name, struct image *im) {
    struct line why = {.n = 0};
    long fd = sc(__NR_openat, AT_FDCWD, (long)path, O_RDONLY | O_CLOEXEC, 0, 0, 0);
    if (BAD(fd)) {
        put(&why, "slr: ");
        put(&why, name);
        fail(&why, "open", fd);
        say(&why);
        return 0;
    }
    int ok = 0;
    for (int memory = begins(how, "memfd"); memory < 2 && !ok; memory++) {
        if (memory && begins(how, "file")) break;
        struct line l = {.n = 0};
        put(&l, "slr: ");
        put(&l, name);
        put(&l, memory ? " memfd" : " file");
        long from = memory ? to_memory((int)fd, &l) : fd;
        ok = from >= 0 && map_elf((int)from, im, &l);
        if (memory && from >= 0) sc(__NR_close, from, 0, 0, 0, 0, 0);
        if (ok) put(&l, " ok");
        say(&l);
    }
    sc(__NR_close, fd, 0, 0, 0, 0, 0);
    return ok;
}

// --- start ----------------------------------------------------------------------------------------------------------

static const char *setting(char **env, const char *name) {
    size_t n = len(name);
    for (; *env; env++) if (begins(*env, name) && (*env)[n] == '=') return *env + n + 1;
    return 0;
}

// is this variable one the settings give the program anew
static int given(char **env, const char *var) {
    for (; *env; env++) {
        if (!begins(*env, "SLR_X_")) continue;
        const char *a = *env + 6, *b = var;
        while (*a && *a == *b && *a != '=') a++, b++;
        if (*a == '=' && *b == '=') return 1;
    }
    return 0;
}

__attribute__((noreturn, used)) void begin(ul *sp) {
    ul argc = sp[0];
    char **argv = (char **)(sp + 1), **env = argv + argc + 1;
    ul nenv = 0;
    while (env[nenv]) nenv++;
    ul *aux = (ul *)(env + nenv + 1), naux = 0;
    while (aux[2 * naux] != AT_NULL) {
        if (aux[2 * naux] == AT_PAGESZ) page = aux[2 * naux + 1];
        naux++;
    }

    const char *prog = setting(env, "SLR_PROG"), *ldso = setting(env, "SLR_LDSO"), *how = setting(env, "SLR_HOW");
    if (!how) how = "auto";
    if (!prog || !ldso) {
        struct line l = {.n = 0};
        put(&l, "slr: no settings");
        say(&l);
        quit(127);
    }
    signals();
    struct image p, d;
    if (!load(prog, how, "program", &p) || !load(ldso, "auto", "loader", &d)) quit(126);

    // the new first stack, below this one: argc, argv, environment, auxiliary vector, as the kernel lays them out
    ul words = 1 + argc + 1 + 1 + 2 * nenv + 1 + 2 * (naux + 1) + 2;
    ul *top = (ul *)(((ul)__builtin_alloca(words * sizeof(ul) + 32) + 15) & ~15UL), *w = top;
    *w++ = argc ? argc : 1;
    for (ul i = 0; i < argc || i == 0; i++) {
        const char *a = i < argc ? argv[i] : prog;
        if (i == 0 && (ends(a, "libsoloistrun.so") || begins(a, "/proc/self/exe"))) a = prog;
        *w++ = (ul)a;
    }
    *w++ = 0;
    for (ul i = 0; i < nenv; i++) {
        if (begins(env[i], "LD_") || begins(env[i], "GLIBC_TUNABLES=") || given(env, env[i])) continue;
        *w++ = (ul)env[i];
    }
    for (ul i = 0; i < nenv; i++) if (begins(env[i], "SLR_X_")) *w++ = (ul)(env[i] + 6);
    *w++ = 0;
    for (ul i = 0; i < naux; i++) {
        ul k = aux[2 * i], v = aux[2 * i + 1];
        switch (k) {
            case AT_PHDR: v = p.phdr; break;
            case AT_PHENT: v = sizeof(Elf64_Phdr); break;
            case AT_PHNUM: v = p.phnum; break;
            case AT_BASE: v = d.bias; break;
            case AT_ENTRY: v = p.entry; break;
            case AT_EXECFN: v = (ul)prog; break;
            case AT_SECURE: v = 0; break;
        }
        *w++ = k;
        *w++ = v;
    }
    *w++ = AT_NULL;
    *w++ = 0;
    jump((ul)top, d.entry);
}
