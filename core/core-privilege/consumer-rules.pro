# Started by class name inside the Shizuku server and the root process.
-keep class com.kizakiworks.dejima.privilege.ShizukuUserService { public <init>(...); }
-keep class com.kizakiworks.dejima.privilege.DejimaRootService { public <init>(); }
-keep class com.kizakiworks.dejima.privilege.IPrivilegedService** { *; }
-keep class com.kizakiworks.dejima.privilege.ILineCallback** { *; }
