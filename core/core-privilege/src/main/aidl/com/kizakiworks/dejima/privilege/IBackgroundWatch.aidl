package com.kizakiworks.dejima.privilege;

interface IBackgroundWatch {
    /** Replaces everything asked for before. finished is the time of a state file the app has already dealt with. Returns what it will not do and why, or null. */
    String configure(boolean navigation, boolean powerKey, String powerTarget, boolean connection, in List<String> developerApps, in List<String> accessibilityApps, in List<String> assistants, String assistantTarget, in List<String> wakeApps, String stateFile, long finished) = 1;
    boolean isWatching() = 2;
    /** What it noticed and decided, for problem reports. */
    List<String> events() = 3;
    // Fixed transaction id required by Shizuku.
    void destroy() = 16777114;
}
