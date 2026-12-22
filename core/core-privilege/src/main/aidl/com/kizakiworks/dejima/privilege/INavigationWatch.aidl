package com.kizakiworks.dejima.privilege;

interface INavigationWatch {
    boolean isWatching() = 1;
    // Fixed transaction id required by Shizuku.
    void destroy() = 16777114;
}
