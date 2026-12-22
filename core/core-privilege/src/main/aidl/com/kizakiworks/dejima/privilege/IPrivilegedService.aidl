package com.kizakiworks.dejima.privilege;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import com.kizakiworks.dejima.privilege.ILineCallback;

interface IPrivilegedService {
    int uid() = 1;
    Bundle exec(in String[] argv, long timeoutMs) = 2;
    Bundle execWithInput(in String[] argv, in ParcelFileDescriptor input, long timeoutMs) = 3;
    void follow(in String[] argv, ILineCallback callback) = 4;
    void stopFollowing(ILineCallback callback) = 5;
    // Fixed transaction id required by Shizuku.
    void destroy() = 16777114;
}
