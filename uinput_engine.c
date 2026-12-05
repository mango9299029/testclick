#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
#include <dirent.h>
#include <pthread.h>
#include <linux/input.h>
#include <linux/uinput.h>

#define MAX_SLOTS 10

static int real_fd = -1;
static int virt_fd = -1;
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;

static int user_slot = 0;
static int slot_active[MAX_SLOTS] = {0};
static int bot_active = 0;

static int panel_max_x = 1200;
static int panel_max_y = 2664;
static int screen_w = 1200;
static int screen_h = 2664;

void emit(int fd, int type, int code, int val) {
    struct input_event ie;
    memset(&ie, 0, sizeof(ie));
    ie.type = type;
    ie.code = code;
    ie.value = val;
    write(fd, &ie, sizeof(ie));
}

int any_finger_down() {
    if (bot_active) return 1;
    for (int i = 0; i < 9; i++) {
        if (slot_active[i]) return 1;
    }
    return 0;
}

int find_touchscreen(char *out_path, size_t len) {
    DIR *dir = opendir("/dev/input");
    if (!dir) return -1;
    struct dirent *ent;
    char path[256];
    unsigned long absbit[(ABS_MAX + 7) / 8];
    unsigned long keybit[(KEY_MAX + 7) / 8];

    while ((ent = readdir(dir)) != NULL) {
        if (strncmp(ent->d_name, "event", 5) != 0) continue;
        snprintf(path, sizeof(path), "/dev/input/%s", ent->d_name);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;

        memset(absbit, 0, sizeof(absbit));
        memset(keybit, 0, sizeof(keybit));
        ioctl(fd, EVIOCGBIT(EV_ABS, sizeof(absbit)), absbit);
        ioctl(fd, EVIOCGBIT(EV_KEY, sizeof(keybit)), keybit);

        int has_x = (absbit[ABS_MT_POSITION_X / 8] >> (ABS_MT_POSITION_X % 8)) & 1;
        int has_y = (absbit[ABS_MT_POSITION_Y / 8] >> (ABS_MT_POSITION_Y % 8)) & 1;
        int has_gamepad = (keybit[BTN_GAMEPAD / 8] >> (BTN_GAMEPAD % 8)) & 1;

        if (has_x && has_y && !has_gamepad) {
            struct input_absinfo abs_x, abs_y;
            if (ioctl(fd, EVIOCGABS(ABS_MT_POSITION_X), &abs_x) == 0 &&
                ioctl(fd, EVIOCGABS(ABS_MT_POSITION_Y), &abs_y) == 0) {
                panel_max_x = abs_x.maximum;
                panel_max_y = abs_y.maximum;
            }
            strncpy(out_path, path, len);
            close(fd);
            closedir(dir);
            return 0;
        }
        close(fd);
    }
    closedir(dir);
    return -1;
}

int create_virtual_touch() {
    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    if (fd < 0) return -1;

    ioctl(fd, UI_SET_EVBIT, EV_KEY);
    ioctl(fd, UI_SET_KEYBIT, BTN_TOUCH);
    ioctl(fd, UI_SET_EVBIT, EV_ABS);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_SLOT);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_POSITION_X);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_POSITION_Y);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_TRACKING_ID);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_TOUCH_MAJOR);
    ioctl(fd, UI_SET_PROPBIT, INPUT_PROP_DIRECT);

    struct uinput_setup usetup;
    memset(&usetup, 0, sizeof(usetup));
    usetup.id.bustype = BUS_VIRTUAL;
    usetup.id.vendor = 0x1234;
    usetup.id.product = 0x5678;
    strcpy(usetup.name, "HookedVirtualTouch");

    struct uinput_abs_setup abs_setup;
    memset(&abs_setup, 0, sizeof(abs_setup));
    abs_setup.code = ABS_MT_SLOT;
    abs_setup.absinfo.minimum = 0;
    abs_setup.absinfo.maximum = 9;
    ioctl(fd, UI_ABS_SETUP, &abs_setup);

    abs_setup.code = ABS_MT_TRACKING_ID;
    abs_setup.absinfo.minimum = 0;
    abs_setup.absinfo.maximum = 65535;
    ioctl(fd, UI_ABS_SETUP, &abs_setup);

    abs_setup.code = ABS_MT_POSITION_X;
    abs_setup.absinfo.minimum = 0;
    abs_setup.absinfo.maximum = panel_max_x;
    ioctl(fd, UI_ABS_SETUP, &abs_setup);

    abs_setup.code = ABS_MT_POSITION_Y;
    abs_setup.absinfo.minimum = 0;
    abs_setup.absinfo.maximum = panel_max_y;
    ioctl(fd, UI_ABS_SETUP, &abs_setup);

    abs_setup.code = ABS_MT_TOUCH_MAJOR;
    abs_setup.absinfo.minimum = 0;
    abs_setup.absinfo.maximum = 255;
    ioctl(fd, UI_ABS_SETUP, &abs_setup);

    ioctl(fd, UI_DEV_SETUP, &usetup);
    ioctl(fd, UI_DEV_CREATE);
    usleep(300000);
    return fd;
}

void *passthrough_thread(void *arg) {
    struct input_event ev;
    while (read(real_fd, &ev, sizeof(ev)) == sizeof(ev)) {
        pthread_mutex_lock(&lock);
        if (ev.type == EV_ABS) {
            if (ev.code == ABS_MT_SLOT) {
                user_slot = ev.value;
                if (user_slot >= 9) user_slot = 8;
                emit(virt_fd, EV_ABS, ABS_MT_SLOT, user_slot);
            } else if (ev.code == ABS_MT_TRACKING_ID) {
                if (ev.value >= 0) slot_active[user_slot] = 1;
                else slot_active[user_slot] = 0;
                emit(virt_fd, EV_ABS, ABS_MT_SLOT, user_slot);
                emit(virt_fd, EV_ABS, ABS_MT_TRACKING_ID, ev.value);
            } else if (ev.code == ABS_MT_POSITION_X || ev.code == ABS_MT_POSITION_Y || ev.code == ABS_MT_TOUCH_MAJOR) {
                emit(virt_fd, EV_ABS, ABS_MT_SLOT, user_slot);
                emit(virt_fd, EV_ABS, ev.code, ev.value);
            }
        } else if (ev.type == EV_KEY && ev.code == BTN_TOUCH) {
            if (ev.value == 1) {
                emit(virt_fd, EV_KEY, BTN_TOUCH, 1);
            } else if (!any_finger_down()) {
                emit(virt_fd, EV_KEY, BTN_TOUCH, 0);
            }
        } else if (ev.type == EV_SYN && ev.code == SYN_REPORT) {
            emit(virt_fd, EV_SYN, SYN_REPORT, 0);
        }
        pthread_mutex_unlock(&lock);
    }
    return NULL;
}

int read_rotation() {
    FILE *fp = fopen("/data/local/tmp/root_autoclick/rot.txt", "r");
    int rot = 0;
    if (fp) {
        if (fscanf(fp, "%d", &rot) != 1) rot = 0;
        fclose(fp);
    }
    return rot;
}

void map_coords(int rot, int x, int y, int *ox, int *oy) {
    int rx, ry;
    if (rot == 1) { rx = screen_w - y; ry = x; }
    else if (rot == 2) { rx = screen_w - x; ry = screen_h - y; }
    else if (rot == 3) { rx = y; ry = screen_h - x; }
    else { rx = x; ry = y; }

    *ox = (int)((long long)rx * panel_max_x / screen_w);
    *oy = (int)((long long)ry * panel_max_y / screen_h);
}

int main(int argc, char **argv) {
    if (argc < 3) return 1;
    screen_w = atoi(argv[1]);
    screen_h = atoi(argv[2]);

    char dev_path[256];
    if (find_touchscreen(dev_path, sizeof(dev_path)) < 0) return 1;

    real_fd = open(dev_path, O_RDONLY);
    if (real_fd < 0) return 1;

    virt_fd = create_virtual_touch();
    if (virt_fd < 0) { close(real_fd); return 1; }

    if (ioctl(real_fd, EVIOCGRAB, 1) < 0) {
        ioctl(virt_fd, UI_DEV_DESTROY);
        close(virt_fd);
        close(real_fd);
        return 1;
    }

    pthread_t pt;
    pthread_create(&pt, NULL, passthrough_thread, NULL);

    int track_id = 1000;
    while (1) {
        FILE *fp = fopen("/data/local/tmp/root_autoclick/config.txt", "r");
        if (!fp) { usleep(200000); continue; }
        int active = 0;
        if (fscanf(fp, "%d", &active) != 1 || active != 1) {
            fclose(fp);
            usleep(150000);
            continue;
        }

        int rot = read_rotation();
        char mode[16];
        int sx, sy, ex, ey, delay, msx, msy, mex, mey;
        int executed = 0;

        while (fscanf(fp, "%15s", mode) == 1) {
            if (strcmp(mode, "tap") == 0) {
                if (fscanf(fp, "%d %d %d", &sx, &sy, &delay) == 3) {
                    if (delay < 20) delay = 20;
                    map_coords(rot, sx, sy, &msx, &msy);

                    pthread_mutex_lock(&lock);
                    bot_active = 1;
                    emit(virt_fd, EV_ABS, ABS_MT_SLOT, 9);
                    emit(virt_fd, EV_ABS, ABS_MT_TRACKING_ID, track_id++);
                    emit(virt_fd, EV_ABS, ABS_MT_POSITION_X, msx);
                    emit(virt_fd, EV_ABS, ABS_MT_POSITION_Y, msy);
                    emit(virt_fd, EV_ABS, ABS_MT_TOUCH_MAJOR, 10);
                    emit(virt_fd, EV_KEY, BTN_TOUCH, 1);
                    emit(virt_fd, EV_SYN, SYN_REPORT, 0);
                    pthread_mutex_unlock(&lock);

                    usleep(12000);

                    pthread_mutex_lock(&lock);
                    bot_active = 0;
                    emit(virt_fd, EV_ABS, ABS_MT_SLOT, 9);
                    emit(virt_fd, EV_ABS, ABS_MT_TRACKING_ID, -1);
                    if (!any_finger_down()) {
                        emit(virt_fd, EV_KEY, BTN_TOUCH, 0);
                    }
                    emit(virt_fd, EV_ABS, ABS_MT_SLOT, user_slot);
                    emit(virt_fd, EV_SYN, SYN_REPORT, 0);
                    pthread_mutex_unlock(&lock);

                    usleep(delay * 1000);
                    executed = 1;
                }
            } else if (strcmp(mode, "swipe") == 0) {
                if (fscanf(fp, "%d %d %d %d %d", &sx, &sy, &ex, &ey, &delay) == 5) {
                    if (delay < 50) delay = 50;
                    map_coords(rot, sx, sy, &msx, &msy);
                    map_coords(rot, ex, ey, &mex, &mey);

                    pthread_mutex_lock(&lock);
                    bot_active = 1;
                    emit(virt_fd, EV_ABS, ABS_MT_SLOT, 9);
                    emit(virt_fd, EV_ABS, ABS_MT_TRACKING_ID, track_id++);
                    emit(virt_fd, EV_ABS, ABS_MT_POSITION_X, msx);
                    emit(virt_fd, EV_ABS, ABS_MT_POSITION_Y, msy);
                    emit(virt_fd, EV_KEY, BTN_TOUCH, 1);
                    emit(virt_fd, EV_SYN, SYN_REPORT, 0);
                    pthread_mutex_unlock(&lock);

                    int steps = 8;
                    for (int i = 1; i <= steps; i++) {
                        int cx = msx + (mex - msx) * i / steps;
                        int cy = msy + (mey - msy) * i / steps;
                        pthread_mutex_lock(&lock);
                        emit(virt_fd, EV_ABS, ABS_MT_SLOT, 9);
                        emit(virt_fd, EV_ABS, ABS_MT_POSITION_X, cx);
                        emit(virt_fd, EV_ABS, ABS_MT_POSITION_Y, cy);
                        emit(virt_fd, EV_ABS, ABS_MT_SLOT, user_slot);
                        emit(virt_fd, EV_SYN, SYN_REPORT, 0);
                        pthread_mutex_unlock(&lock);
                        usleep((delay * 1000) / steps);
                    }

                    pthread_mutex_lock(&lock);
                    bot_active = 0;
                    emit(virt_fd, EV_ABS, ABS_MT_SLOT, 9);
                    emit(virt_fd, EV_ABS, ABS_MT_TRACKING_ID, -1);
                    if (!any_finger_down()) {
                        emit(virt_fd, EV_KEY, BTN_TOUCH, 0);
                    }
                    emit(virt_fd, EV_ABS, ABS_MT_SLOT, user_slot);
                    emit(virt_fd, EV_SYN, SYN_REPORT, 0);
                    pthread_mutex_unlock(&lock);

                    usleep(30000);
                    executed = 1;
                }
            }
        }
        fclose(fp);
        if (!executed) usleep(100000);
    }
    return 0;
}
