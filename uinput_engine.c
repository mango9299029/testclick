#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
#include <linux/uinput.h>

void emit(int fd, int type, int code, int val) {
    struct input_event ie;
    memset(&ie, 0, sizeof(ie));
    ie.type = type;
    ie.code = code;
    ie.value = val;
    write(fd, &ie, sizeof(ie));
}

int get_rotation() {
    FILE *fp = popen("dumpsys input | grep SurfaceOrientation | head -n 1 | awk '{print $2}'", "r");
    int rot = 0;
    if (fp) {
        fscanf(fp, "%d", &rot);
        pclose(fp);
    }
    return rot;
}

void map_coords(int rot, int w, int h, int x, int y, int *ox, int *oy) {
    if (rot == 1) { *ox = w - y; *oy = x; }
    else if (rot == 2) { *ox = w - x; *oy = h - y; }
    else if (rot == 3) { *ox = y; *oy = h - x; }
    else { *ox = x; *oy = y; }
}

int main(int argc, char **argv) {
    if (argc < 3) return 1;
    int width = atoi(argv[1]);
    int height = atoi(argv[2]);

    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    if (fd < 0) return 1;

    ioctl(fd, UI_SET_EVBIT, EV_KEY);
    ioctl(fd, UI_SET_KEYBIT, BTN_TOUCH);
    ioctl(fd, UI_SET_EVBIT, EV_ABS);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_SLOT);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_POSITION_X);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_POSITION_Y);
    ioctl(fd, UI_SET_ABSBIT, ABS_MT_TRACKING_ID);
    ioctl(fd, UI_SET_PROPBIT, INPUT_PROP_DIRECT);

    struct uinput_setup usetup;
    memset(&usetup, 0, sizeof(usetup));
    usetup.id.bustype = BUS_VIRTUAL;
    usetup.id.vendor = 0x1234;
    usetup.id.product = 0x5678;
    strcpy(usetup.name, "Honor200_VirtualTouch");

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
    abs_setup.absinfo.maximum = width;
    ioctl(fd, UI_ABS_SETUP, &abs_setup);

    abs_setup.code = ABS_MT_POSITION_Y;
    abs_setup.absinfo.minimum = 0;
    abs_setup.absinfo.maximum = height;
    ioctl(fd, UI_ABS_SETUP, &abs_setup);

    ioctl(fd, UI_DEV_SETUP, &usetup);
    ioctl(fd, UI_DEV_CREATE);
    sleep(1);

    int track_id = 100;
    while (1) {
        FILE *fp = fopen("/data/local/tmp/root_autoclick/config.txt", "r");
        if (!fp) { usleep(200000); continue; }
        int active = 0;
        if (fscanf(fp, "%d", &active) != 1 || active != 1) {
            fclose(fp);
            usleep(100000);
            continue;
        }
        int rot = get_rotation();
        char mode[16];
        int sx, sy, ex, ey, delay, msx, msy, mex, mey;
        while (fscanf(fp, "%15s", mode) == 1) {
            if (strcmp(mode, "tap") == 0) {
                if (fscanf(fp, "%d %d %d", &sx, &sy, &delay) == 3) {
                    map_coords(rot, width, height, sx, sy, &msx, &msy);
                    emit(fd, EV_ABS, ABS_MT_SLOT, 0);
                    emit(fd, EV_ABS, ABS_MT_TRACKING_ID, track_id++);
                    emit(fd, EV_ABS, ABS_MT_POSITION_X, msx);
                    emit(fd, EV_ABS, ABS_MT_POSITION_Y, msy);
                    emit(fd, EV_KEY, BTN_TOUCH, 1);
                    emit(fd, EV_SYN, SYN_REPORT, 0);
                    usleep(15000);
                    emit(fd, EV_ABS, ABS_MT_TRACKING_ID, -1);
                    emit(fd, EV_KEY, BTN_TOUCH, 0);
                    emit(fd, EV_SYN, SYN_REPORT, 0);
                    usleep(delay * 1000);
                }
            } else if (strcmp(mode, "swipe") == 0) {
                if (fscanf(fp, "%d %d %d %d %d", &sx, &sy, &ex, &ey, &delay) == 5) {
                    map_coords(rot, width, height, sx, sy, &msx, &msy);
                    map_coords(rot, width, height, ex, ey, &mex, &mey);
                    emit(fd, EV_ABS, ABS_MT_SLOT, 0);
                    emit(fd, EV_ABS, ABS_MT_TRACKING_ID, track_id++);
                    emit(fd, EV_ABS, ABS_MT_POSITION_X, msx);
                    emit(fd, EV_ABS, ABS_MT_POSITION_Y, msy);
                    emit(fd, EV_KEY, BTN_TOUCH, 1);
                    emit(fd, EV_SYN, SYN_REPORT, 0);
                    int steps = 10;
                    for (int i = 1; i <= steps; i++) {
                        int cx = msx + (mex - msx) * i / steps;
                        int cy = msy + (mey - msy) * i / steps;
                        emit(fd, EV_ABS, ABS_MT_POSITION_X, cx);
                        emit(fd, EV_ABS, ABS_MT_POSITION_Y, cy);
                        emit(fd, EV_SYN, SYN_REPORT, 0);
                        usleep((delay * 1000) / steps);
                    }
                    emit(fd, EV_ABS, ABS_MT_TRACKING_ID, -1);
                    emit(fd, EV_KEY, BTN_TOUCH, 0);
                    emit(fd, EV_SYN, SYN_REPORT, 0);
                    usleep(50000);
                }
            }
        }
        fclose(fp);
    }
    ioctl(fd, UI_DEV_DESTROY);
    close(fd);
    return 0;
}
