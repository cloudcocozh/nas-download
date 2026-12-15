package com.nastool.mobile;

import android.hardware.biometrics.BiometricManager;
import android.os.Build;

/** Shared authenticator and copy policy for the local startup lock. */
final class BiometricPolicy {
    private BiometricPolicy() {}

    static int allowedAuthenticators(int sdkInt) {
        return sdkInt >= Build.VERSION_CODES.R
                ? BiometricManager.Authenticators.BIOMETRIC_WEAK
                : 0;
    }

    static String unlockTitle() { return "生物识别解锁"; }
    static String promptTitle() { return "验证身份"; }
    static String unlockButton() { return "使用生物识别解锁"; }
    static String passwordFallback() { return "使用账号密码"; }

    static String protectionStatus(boolean enabled) {
        return enabled ? "生物识别启动保护已开启" : "生物识别启动保护未开启";
    }

    static String protectionAction(boolean enabled) {
        return enabled ? "关闭生物识别验证" : "开启生物识别验证";
    }
}
