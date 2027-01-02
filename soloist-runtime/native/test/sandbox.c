// Puts the system call filter of an Android 17 app on itself, then becomes the program named on the command line:
// sandbox PROGRAM [ARGS…]. For tests on a computer, so that what the filter does to a Linux program is seen without a
// phone. As on Android, a call that is not allowed is answered with the signal SIGSYS.
//
// arm64: the numbers allowed to apps, read out of Google's Android 17 system image (android-37.0 r06, arm64_app_filter
// in libseccomp_policy.so, 12-26). x86_64: only the calls below are refused; the emulator in CI has the real filter.
#define _GNU_SOURCE
#include <errno.h>
#include <linux/audit.h>
#include <linux/filter.h>
#include <linux/seccomp.h>
#include <signal.h>
#include <stddef.h>
#include <stdio.h>
#include <string.h>
#include <sys/prctl.h>
#include <sys/syscall.h>
#include <unistd.h>

#if defined(__aarch64__)
#define ARCH AUDIT_ARCH_AARCH64
#define LISTED SECCOMP_RET_ALLOW
#define OTHERS SECCOMP_RET_TRAP
static const int calls[][2] = {
    {0, 17}, {19, 38}, {41, 41}, {43, 50}, {52, 57}, {59, 88}, {90, 98}, {101, 103}, {107, 111}, {113, 115}, {117, 141},
    {147, 148}, {150, 150}, {153, 158}, {160, 160}, {163, 169}, {172, 179}, {198, 201}, {203, 216}, {220, 223}, {226, 233},
    {240, 243}, {260, 261}, {267, 271}, {274, 287}, {291, 291}, {424, 424}, {434, 441}, {444, 446}, {452, 452}, {462, 466}};
#else
#define ARCH AUDIT_ARCH_X86_64
#define LISTED SECCOMP_RET_TRAP
#define OTHERS SECCOMP_RET_ALLOW
static const int calls[][2] = {{SYS_shmget, SYS_shmctl}, {SYS_accept, SYS_accept}, {SYS_semget, SYS_semctl}, {SYS_shmdt, SYS_msgctl},
    {SYS_mbind, SYS_get_mempolicy}, {SYS_set_robust_list, SYS_get_robust_list}, {SYS_rseq, SYS_rseq}, {425, 427}, {449, 449},
    // (old calls that ARM never had, seen refused in the emulator)
    {SYS_poll, SYS_poll}, {SYS_access, SYS_access}, {SYS_dup2, SYS_dup2}, {SYS_rename, SYS_rmdir}, {SYS_unlink, SYS_unlink},
    {SYS_readlink, SYS_chmod}, {SYS_epoll_wait, SYS_epoll_wait}};
#endif

int main(int argc, char **argv) {
    if (argc < 2) return 2;
    struct sock_filter f[4 * (sizeof calls / sizeof *calls) + 8];
    int n = 0;
    f[n++] = (struct sock_filter)BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, arch));
    f[n++] = (struct sock_filter)BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, ARCH, 1, 0);
    f[n++] = (struct sock_filter)BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_KILL_PROCESS);
    f[n++] = (struct sock_filter)BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, nr));
    for (size_t i = 0; i < sizeof calls / sizeof *calls; i++) {
        f[n++] = (struct sock_filter)BPF_JUMP(BPF_JMP | BPF_JGE | BPF_K, (unsigned)calls[i][0], 0, 2);
        f[n++] = (struct sock_filter)BPF_JUMP(BPF_JMP | BPF_JGT | BPF_K, (unsigned)calls[i][1], 1, 0);
        f[n++] = (struct sock_filter)BPF_STMT(BPF_RET | BPF_K, LISTED);
    }
    f[n++] = (struct sock_filter)BPF_STMT(BPF_RET | BPF_K, OTHERS);
    struct sock_fprog p = {(unsigned short)n, f};
    // as Android's app process starts out: the program after it inherits neither handler nor mask
    signal(SIGSYS, SIG_DFL);
    if (prctl(PR_SET_NO_NEW_PRIVS, 1, 0, 0, 0) || prctl(PR_SET_SECCOMP, SECCOMP_MODE_FILTER, &p)) {
        perror("filter");
        return 1;
    }
    execv(argv[1], argv + 1);
    perror(argv[1]);
    return 1;
}
