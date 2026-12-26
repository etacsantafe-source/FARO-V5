#define _GNU_SOURCE
#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/types.h>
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

/* Same dirfd no-replace primitive, two disjoint validated entry contracts. */
static jint publish_checked(JNIEnv *env, jstring directory, jlong dir_dev, jlong dir_ino,
    jstring source, jlong source_dev, jlong source_ino, jstring destination,
    int beta, jint expected_uid) {
    if (!directory || !source || !destination) return EINVAL;
    const char *dir = (*env)->GetStringUTFChars(env, directory, NULL);
    const char *a = (*env)->GetStringUTFChars(env, source, NULL);
    const char *b = (*env)->GetStringUTFChars(env, destination, NULL);
    int fd = -1;
    int result = EINVAL;
    int names_ok = beta ? (a && b && strcmp(a, ".beta-first-pointer-v1.tmp") == 0 &&
        strcmp(b, "active-00000000000000000001.bin") == 0) : (temporary(a) && pointer(b));
    if (dir && dir[0] == '/' && names_ok && (!beta || (expected_uid >= 0 && (uid_t)expected_uid == getuid()))) {
        fd = open(dir, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
        if (fd < 0) result = errno;
        else {
            struct stat d = {0}, s = {0};
            if (fstat(fd, &d) < 0) result = errno;
            else if (!S_ISDIR(d.st_mode) || (jlong)d.st_dev != dir_dev || (jlong)d.st_ino != dir_ino ||
                     (beta && (d.st_uid != (uid_t)expected_uid || (d.st_mode & 0777) != 0700)))
                result = ESTALE;
            else if (fstatat(fd, a, &s, AT_SYMLINK_NOFOLLOW) < 0) result = errno;
            else if (!S_ISREG(s.st_mode) || s.st_nlink != 1 ||
                     (jlong)s.st_dev != source_dev || (jlong)s.st_ino != source_ino ||
                     (beta && (s.st_uid != (uid_t)expected_uid || (s.st_mode & 0777) != 0600))) result = ESTALE;
            else if (renameat2(fd, a, fd, b, RENAME_NOREPLACE) < 0) result = errno;
            else if (fsync(fd) < 0) result = errno;
            else if (beta) {
                struct stat published = {0}, leftover = {0};
                if (fstatat(fd, b, &published, AT_SYMLINK_NOFOLLOW) < 0) result = errno;
                else if (!S_ISREG(published.st_mode) || published.st_nlink != 1 ||
                         (jlong)published.st_dev != source_dev || (jlong)published.st_ino != source_ino ||
                         published.st_uid != (uid_t)expected_uid) result = ESTALE;
                else if (fstatat(fd, a, &leftover, AT_SYMLINK_NOFOLLOW) == 0) result = ESTALE;
                else if (errno != ENOENT) result = errno;
                else result = 0;
            } else result = 0;
        }
    }
    if (fd >= 0 && close(fd) < 0 && result == 0) result = errno;
    if (b) (*env)->ReleaseStringUTFChars(env, destination, b);
    if (a) (*env)->ReleaseStringUTFChars(env, source, a);
    if (dir) (*env)->ReleaseStringUTFChars(env, directory, dir);
    return (jint)result;
}

JNIEXPORT jint JNICALL Java_ar_com_faro_v5_app_FaroV5Sql16AndroidNoReplace_publishNative(
    JNIEnv *env, jobject ignored, jstring directory, jlong dir_dev, jlong dir_ino,
    jstring source, jlong source_dev, jlong source_ino, jstring destination) {
    (void) ignored;
    return publish_checked(env, directory, dir_dev, dir_ino, source, source_dev, source_ino, destination, 0, 0);
}

JNIEXPORT jint JNICALL Java_ar_com_faro_v5_app_FaroV5Sql16AndroidNoReplace_publishBetaNative(
    JNIEnv *env, jobject ignored, jstring directory, jlong dir_dev, jlong dir_ino,
    jstring source, jlong source_dev, jlong source_ino, jstring destination, jint uid) {
    (void) ignored;
    return publish_checked(env, directory, dir_dev, dir_ino, source, source_dev, source_ino, destination, 1, uid);
}
