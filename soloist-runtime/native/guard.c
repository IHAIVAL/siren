// The guard (docs/SOLOIST_PHONE_PLAN.md 10.3 나): a small library that glibc's loader puts in front of the program
// (LD_PRELOAD). It keeps what the launcher set up in place and fills the few gaps between a Linux system and an
// Android app's sandbox:
//   signals    the program may neither replace nor block SIGSYS: the launcher's handler answers the system calls the
//              sandbox refuses, and without it the first of them would end the process. Every other signal is the
//              program's own (its crash reporter works).
//   accept     asks for accept4, the one the sandbox has
//   files      a few paths Android does not have are read from the app's folder (SLR_MAP="from=to;from=to")
//   addresses  getifaddrs answers from the socket ioctls an app may use; glibc's own way (netlink) is closed to apps
//   listen     tells the app the port of a socket opened to the network, for the announcement on the Wi-Fi
//   LD_…       leaves the environment once glibc has read it, so that a program started from here does not get it
// Nothing it sees of the program is kept or passed on but the lines written to standard error ("slr: …").
#define _GNU_SOURCE
#undef _FORTIFY_SOURCE
#include <arpa/inet.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <ifaddrs.h>
#include <net/if.h>
#include <netinet/in.h>
#include <pthread.h>
#include <signal.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <unistd.h>

#define OUT __attribute__((visibility("default")))
#define REAL(name) ({ \
    static __typeof__(&name) real; \
    __typeof__(&name) got = __atomic_load_n(&real, __ATOMIC_ACQUIRE); \
    if (!got) { got = (__typeof__(&name))dlsym(RTLD_NEXT, #name); __atomic_store_n(&real, got, __ATOMIC_RELEASE); } \
    got; })

__attribute__((format(printf, 1, 2))) static void say(const char *f, ...) {
    char b[300];
    int keep = errno, n = snprintf(b, sizeof b, "slr: ");
    va_list a;
    va_start(a, f);
    n += vsnprintf(b + n, sizeof b - (size_t)n - 1, f, a);
    va_end(a);
    if (n > (int)sizeof b - 2) n = sizeof b - 2;
    b[n++] = '\n';
    if (write(2, b, (size_t)n) < 0) {}
    errno = keep;
}

// --- signals --------------------------------------------------------------------------------------------------------

OUT int sigaction(int sig, const struct sigaction *act, struct sigaction *old) {
    if (sig != SIGSYS) return REAL(sigaction)(sig, act, old);
    if (act) say("kept SIGSYS");
    if (old) {
        memset(old, 0, sizeof *old);
        old->sa_handler = SIG_DFL;
    }
    return 0;
}

OUT sighandler_t signal(int sig, sighandler_t h) {
    if (sig != SIGSYS) return REAL(signal)(sig, h);
    say("kept SIGSYS");
    return SIG_DFL;
}

static const sigset_t *without_sys(int how, const sigset_t *set, sigset_t *copy) {
    if (!set || how == SIG_UNBLOCK || sigismember(set, SIGSYS) != 1) return set;
    *copy = *set;
    sigdelset(copy, SIGSYS);
    return copy;
}

OUT int sigprocmask(int how, const sigset_t *restrict set, sigset_t *restrict old) {
    sigset_t c;
    return REAL(sigprocmask)(how, without_sys(how, set, &c), old);
}

OUT int pthread_sigmask(int how, const sigset_t *restrict set, sigset_t *restrict old) {
    sigset_t c;
    return REAL(pthread_sigmask)(how, without_sys(how, set, &c), old);
}

// --- accept, listen -------------------------------------------------------------------------------------------------

OUT int accept(int fd, struct sockaddr *restrict a, socklen_t *restrict n) { return accept4(fd, a, n, 0); }

OUT int listen(int fd, int backlog) {
    int r = REAL(listen)(fd, backlog);
    if (r == 0) {
        struct sockaddr_storage s;
        socklen_t n = sizeof s;
        if (getsockname(fd, (struct sockaddr *)&s, &n) == 0) {
            if (s.ss_family == AF_INET) {
                struct sockaddr_in *v4 = (void *)&s;
                if ((ntohl(v4->sin_addr.s_addr) >> 24) != 127) say("listens %d", ntohs(v4->sin_port));
            } else if (s.ss_family == AF_INET6) {
                struct sockaddr_in6 *v6 = (void *)&s;
                if (!IN6_IS_ADDR_LOOPBACK(&v6->sin6_addr)) say("listens %d", ntohs(v6->sin6_port));
            }
        }
        errno = 0;
    }
    return r;
}

// --- files ----------------------------------------------------------------------------------------------------------

static char map_text[2048];

static const char *mapped(const char *path, char *to, size_t room) {
    if (!path || path[0] != '/' || !map_text[0]) return path;
    size_t n = strlen(path);
    for (const char *p = map_text; p && *p; p = strchr(p, ';') ? strchr(p, ';') + 1 : NULL) {
        if (strncmp(p, path, n) || p[n] != '=') continue;
        size_t k = strcspn(p + n + 1, ";");
        if (k >= room) return path;
        memcpy(to, p + n + 1, k);
        to[k] = 0;
        return to;
    }
    return path;
}
#define MAPPED(p) char map_buf_[512]; p = mapped(p, map_buf_, sizeof map_buf_)

#define OPEN(name) \
    OUT int name(const char *path, int flags, ...) { \
        mode_t mode = 0; \
        if (flags & (O_CREAT | __O_TMPFILE)) { \
            va_list a; \
            va_start(a, flags); \
            mode = va_arg(a, mode_t); \
            va_end(a); \
        } \
        MAPPED(path); \
        return REAL(name)(path, flags, mode); \
    }
OPEN(open)
OPEN(open64)

#define FOPEN(name) \
    OUT FILE *name(const char *restrict path, const char *restrict mode) { \
        MAPPED(path); \
        return REAL(name)(path, mode); \
    }
FOPEN(fopen)
FOPEN(fopen64)

OUT int access(const char *path, int mode) {
    MAPPED(path);
    return REAL(access)(path, mode);
}
OUT int stat(const char *restrict path, struct stat *restrict b) {
    MAPPED(path);
    return REAL(stat)(path, b);
}
OUT int stat64(const char *restrict path, struct stat64 *restrict b) {
    MAPPED(path);
    return REAL(stat64)(path, b);
}
// (what programs built before glibc 2.33, or with checks on, call instead)
int __open_2(const char *path, int flags);
int __open64_2(const char *path, int flags);
int __xstat(int v, const char *path, struct stat *b);
int __xstat64(int v, const char *path, struct stat64 *b);
OUT int __open_2(const char *path, int flags) { return open(path, flags); }
OUT int __open64_2(const char *path, int flags) { return open64(path, flags); }
OUT int __xstat(int v, const char *path, struct stat *b) {
    (void)v;
    return stat(path, b);
}
OUT int __xstat64(int v, const char *path, struct stat64 *b) {
    (void)v;
    return stat64(path, b);
}

// --- this device's addresses ----------------------------------------------------------------------------------------

struct one {
    struct ifaddrs i;
    struct sockaddr_in addr, mask, dst;
    char name[IFNAMSIZ];
};

OUT int getifaddrs(struct ifaddrs **out) {
    *out = NULL;
    int fd = socket(AF_INET, SOCK_DGRAM | SOCK_CLOEXEC, 0);
    if (fd < 0) return -1;
    struct ifreq got[64];
    struct ifconf c = {.ifc_len = sizeof got, .ifc_req = got};
    if (ioctl(fd, SIOCGIFCONF, &c) < 0) {
        int e = errno;
        close(fd);
        say("addresses errno %d", e);
        errno = e;
        return -1;
    }
    int n = c.ifc_len / (int)sizeof got[0], wide = 0;
    struct one *all = calloc((size_t)n + 1, sizeof *all);
    for (int k = 0; all && k < n; k++) {
        struct one *o = &all[k];
        struct ifreq r;
        memcpy(o->name, got[k].ifr_name, IFNAMSIZ - 1);
        o->i.ifa_name = o->name;
        memcpy(&o->addr, &got[k].ifr_addr, sizeof o->addr);
        o->i.ifa_addr = (struct sockaddr *)&o->addr;
        memset(&r, 0, sizeof r);
        memcpy(r.ifr_name, o->name, IFNAMSIZ);
        if (ioctl(fd, SIOCGIFFLAGS, &r) == 0) o->i.ifa_flags = (unsigned short)r.ifr_flags;
        else o->i.ifa_flags = IFF_UP | IFF_RUNNING | IFF_MULTICAST | IFF_BROADCAST;
        if (ioctl(fd, SIOCGIFNETMASK, &r) == 0) {
            memcpy(&o->mask, &r.ifr_netmask, sizeof o->mask);
            o->i.ifa_netmask = (struct sockaddr *)&o->mask;
        }
        if ((o->i.ifa_flags & IFF_BROADCAST) && ioctl(fd, SIOCGIFBRDADDR, &r) == 0) {
            memcpy(&o->dst, &r.ifr_broadaddr, sizeof o->dst);
            o->i.ifa_broadaddr = (struct sockaddr *)&o->dst;
        }
        if (!(o->i.ifa_flags & IFF_LOOPBACK)) wide++;
        if (k) all[k - 1].i.ifa_next = &o->i;
    }
    close(fd);
    static int told;
    if (!__atomic_exchange_n(&told, 1, __ATOMIC_RELAXED)) say("addresses %d, not loopback %d", n, wide);
    if (n && all) *out = &all[0].i;
    else free(all);
    return all ? 0 : -1;
}

OUT void freeifaddrs(struct ifaddrs *a) { free(a); } // (the first one is the start of the block)

// --------------------------------------------------------------------------------------------------------------------

__attribute__((constructor)) static void start(void) {
    const char *m = getenv("SLR_MAP");
    if (m && strlen(m) < sizeof map_text) strcpy(map_text, m);
    unsetenv("LD_PRELOAD");
    unsetenv("LD_LIBRARY_PATH");
    unsetenv("LD_DEBUG");
}
