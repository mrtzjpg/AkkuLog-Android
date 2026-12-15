package com.akku.tracker.shizuku;

import android.os.ParcelFileDescriptor;

interface IShellUserService {
    String execute(in String[] args);
    ParcelFileDescriptor executeToPipe(in String[] args);
    void destroy();
}
