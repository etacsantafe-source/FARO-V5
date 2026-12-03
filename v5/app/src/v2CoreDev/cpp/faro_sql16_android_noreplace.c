#define _GNU_SOURCE
#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

static int temporary(const char *p) {
    if (!p || strlen(p) != 52 || strncmp(p, ".p2-pointer-", 12) != 0 ||
        strcmp(p + 48, ".tmp") != 0) return 0;
    for (unsigned i = 0; i < 36; ++i) {
        const char c = p[12 + i];
        if (i == 8 || i == 13 || i == 18 || i == 23) { if (c != '-') return 0; }
        else if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return 0;
    }
    return 1;
}

static int pointer(const char *p) {
    if (!p || strlen(p) != 31 || strncmp(p, "active-", 7) != 0 || strcmp(p + 27, ".bin") != 0)
        return 0;
    for (unsigned i = 7; i < 27; ++i) if (p[i] < '0' || p[i] > '9') return 0;
    return 1;
}

JNIEXPORT jint JNICALL Java_ar_com_faro_v5_app_FaroV5Sql16AndroidNoReplace_publishNative(
    JNIEnv *env, jobject ignored, jstring directory, jlong dir_dev, jlong dir_ino,
    jstring source, jlong source_dev, jlong source_ino, jstring destination) {
    (void) ignored;
    if (!directory || !source || !destination) return EINVAL;
    const char *dir = (*env)->GetStringUTFChars(env, directory, NULL);
    const char *a = (*env)->GetStringUTFChars(env, source, NULL);
    const char *b = (*env)->GetStringUTFChars(env, destination, NULL);
    int fd = -1;
    int result = EINVAL;
    if (dir && dir[0] == '/' && temporary(a) && pointer(b)) {
        fd = open(dir, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
        if (fd < 0) result = errno;
        else {
            struct stat d = {0}, s = {0};
            if (fstat(fd, &d) < 0) result = errno;
            else if (!S_ISDIR(d.st_mode) || (jlong)d.st_dev != dir_dev || (jlong)d.st_ino != dir_ino)
                result = ESTALE;
            else if (fstatat(fd, a, &s, AT_SYMLINK_NOFOLLOW) < 0) result = errno;
            else if (!S_ISREG(s.st_mode) || s.st_nlink != 1 ||
                     (jlong)s.st_dev != source_dev || (jlong)s.st_ino != source_ino) result = ESTALE;
            else if (renameat2(fd, a, fd, b, RENAME_NOREPLACE) < 0) result = errno;
            else if (fsync(fd) < 0) result = errno;
            else result = 0;
        }
    }
    if (fd >= 0 && close(fd) < 0 && result == 0) result = errno;
    if (b) (*env)->ReleaseStringUTFChars(env, destination, b);
    if (a) (*env)->ReleaseStringUTFChars(env, source, a);
    if (dir) (*env)->ReleaseStringUTFChars(env, directory, dir);
    return (jint)result;
}
