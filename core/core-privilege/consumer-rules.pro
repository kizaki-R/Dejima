# Started by class name inside the Shizuku server and the root process.
-keep class com.kizakiworks.dejima.privilege.ShizukuUserService { public <init>(...); }
-keep class com.kizakiworks.dejima.privilege.DejimaRootService { public <init>(); }
-keep class com.kizakiworks.dejima.privilege.ShizukuNavigationWatch { public <init>(...); }
-keep class com.kizakiworks.dejima.privilege.NavigationWatchRootService { public <init>(); }
-keep class com.kizakiworks.dejima.privilege.INavigationWatch** { *; }
-keep class com.kizakiworks.dejima.privilege.IPrivilegedService** { *; }
-keep class com.kizakiworks.dejima.privilege.ILineCallback** { *; }
