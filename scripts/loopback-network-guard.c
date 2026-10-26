// Runtime-only guard for this Linux smoke: Java/Netty use libc with native
// Netty transport disabled. Reject outbound names/addresses before network I/O.
#define _GNU_SOURCE
#include <arpa/inet.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <netdb.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>

static int deny(const char *operation, const struct sockaddr *address) {
    const char *path = getenv("IMMPTL_LOOPBACK_DENIALS");
    if (path) {
        int fd = open(path, O_WRONLY | O_CREAT | O_APPEND, 0600);
        if (fd >= 0) { dprintf(fd, "pid=%ld denied operation=%s family=%d\n", (long)getpid(), operation, address ? address->sa_family : -1); close(fd); }
    }
    errno = EACCES;
    return -1;
}
static int allowed(const struct sockaddr *address) {
    if (!address || address->sa_family == AF_UNIX || address->sa_family == AF_UNSPEC) return 1;
    if (address->sa_family == AF_INET) return ((const struct sockaddr_in *)address)->sin_addr.s_addr == htonl(INADDR_LOOPBACK);
    if (address->sa_family == AF_INET6) return IN6_IS_ADDR_LOOPBACK(&((const struct sockaddr_in6 *)address)->sin6_addr);
    return 0;
}
int connect(int fd, const struct sockaddr *address, socklen_t size) {
    if (!allowed(address)) return deny(__func__, address);
    // An integrated/settings smoke needs no IP connection. A separate socket
    // probe can opt in to one exact numeric IPv4 loopback port instead.
    const char *port = getenv("IMMPTL_LOOPBACK_PORT");
    if (port && address && (address->sa_family == AF_INET || address->sa_family == AF_INET6)) {
        char *end = NULL;
        long requested = strtol(port, &end, 10);
        if (!*port || *end || requested <= 0 || requested > 65535 || address->sa_family != AF_INET
            || ntohs(((const struct sockaddr_in *)address)->sin_port) != requested) return deny(__func__, address);
    }
    int (*original)(int,const struct sockaddr *,socklen_t) = dlsym(RTLD_NEXT, "connect");
    return original(fd,address,size);
}
int bind(int fd, const struct sockaddr *address, socklen_t size) {
    if (!allowed(address)) return deny(__func__, address);
    int (*original)(int,const struct sockaddr *,socklen_t) = dlsym(RTLD_NEXT, "bind");
    return original(fd,address,size);
}
ssize_t sendto(int fd, const void *buffer, size_t length, int flags, const struct sockaddr *address, socklen_t size) {
    if (!allowed(address)) return deny(__func__, address);
    ssize_t (*original)(int,const void *,size_t,int,const struct sockaddr *,socklen_t) = dlsym(RTLD_NEXT, "sendto");
    return original(fd,buffer,length,flags,address,size);
}
ssize_t sendmsg(int fd, const struct msghdr *message, int flags) {
    if (!allowed(message->msg_name)) return deny(__func__, message->msg_name);
    ssize_t (*original)(int,const struct msghdr *,int) = dlsym(RTLD_NEXT, "sendmsg");
    return original(fd,message,flags);
}
int getaddrinfo(const char *node, const char *service, const struct addrinfo *hints, struct addrinfo **result) {
    int (*original)(const char *,const char *,const struct addrinfo *,struct addrinfo **) = dlsym(RTLD_NEXT, "getaddrinfo");
    char hostname[256] = {0}; gethostname(hostname, sizeof(hostname)-1);
    if (node && (!strcmp(node,"localhost") || !strcmp(node,hostname))) node = "127.0.0.1";
    if (node && strcmp(node,"127.0.0.1") && strcmp(node,"::1")) { deny(node, NULL); return EAI_FAIL; }
    return original(node,service,hints,result);
}
