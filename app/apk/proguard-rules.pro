# Excessive obfuscation
-flattenpackagehierarchy
-allowaccessmodification

# libsu resolves RootServerMain and other internal classes by their literal
# name at runtime (it launches them through app_process). Package flattening /
# obfuscation renames them, so the by-name lookup fails with
# ClassNotFoundException and the root server aborts. Keep libsu names intact.
-keep class com.topjohnwu.superuser.** { *; }
