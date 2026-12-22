package com.kizakiworks.dejima.privilege;

oneway interface ILineCallback {
    void onLine(String line);
    void onEnd(int exitCode);
}
