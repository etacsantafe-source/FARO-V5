#define _GNU_SOURCE
#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

/* Test APK only. Scope both names to the same opened directory, never emulating no-clobber. */
static int leaf(const char *name) {
    if (name == NULL || strlen(name) == 0 || strlen(name) > 64 ||
        strcmp(name, ".") == 0 || strcmp(name, "..") == 0) return 0;
    for (const char *p = name; *p; ++p) {
        if (!((*p >= 'a' && *p <= 'z') || (*p >= '0' && *p <= '9') || *p == '-' || *p == '.')) return 0;
    }
    return 1;
}

JNIEXPORT jint JNICALL
Java_ar_com_faro_v5_app_S4W05KitchenSql16PlatformApi35Test_renameNoClobber(
    JNIEnv *env, jobject unused, jstring root, jstring from, jstring to) {
    (void) unused;
    if (root == NULL || from == NULL || to == NULL) return EINVAL;
    const char *dir = (*env)->GetStringUTFChars(env, root, NULL);
    const char *a = (*env)->GetStringUTFChars(env, from, NULL);
    const char *b = (*env)->GetStringUTFChars(env, to, NULL);
    int fd = -1;
    int result = EINVAL;
    if (dir != NULL && leaf(a) && leaf(b) && strcmp(a, b) != 0) {
        fd = open(dir, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
        if (fd < 0) result = errno;
        else {
            struct stat st = {0};
            if (fstatat(fd, a, &st, AT_SYMLINK_NOFOLLOW) < 0) result = errno;
            else if (!S_ISREG(st.st_mode) || st.st_nlink != 1) result = EINVAL;
            else if (renameat2(fd, a, fd, b, RENAME_NOREPLACE) < 0) result = errno;
            else if (fsync(fd) < 0) result = errno;
            else result = 0;
        }
    }
    if (fd >= 0 && close(fd) < 0 && result == 0) result = errno;
    if (b != NULL) (*env)->ReleaseStringUTFChars(env, to, b);
    if (a != NULL) (*env)->ReleaseStringUTFChars(env, from, a);
    if (dir != NULL) (*env)->ReleaseStringUTFChars(env, root, dir);
    return (jint) result;
}
