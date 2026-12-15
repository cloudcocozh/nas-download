package com.nastool.mobile;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.concurrent.Executor;

final class BiometricHelper {
    interface Callback {
        void onSuccess();
        void onCancel();
        void onError(String message);
    }

    private BiometricHelper() {}

    static boolean isAvailable(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return isAvailableR(activity);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return isAvailableQ(activity);
            return isFingerprintAvailable(activity);
        } catch (Exception ignored) {
            return false;
        }
    }

    static String unavailableReason(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return unavailableReasonR(activity);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return unavailableReasonQ(activity);
            FingerprintManager manager = (FingerprintManager) activity.getSystemService(Activity.FINGERPRINT_SERVICE);
            if (manager == null || !manager.isHardwareDetected()) return "该设备没有可用的生物识别硬件";
            if (!manager.hasEnrolledFingerprints()) return "请先在系统设置中录入指纹";
        } catch (Exception ignored) {}
        return "生物识别当前不可用";
    }

    private static boolean isFingerprintAvailable(Activity activity) {
        FingerprintManager manager = (FingerprintManager) activity.getSystemService(Activity.FINGERPRINT_SERVICE);
        return manager != null && manager.isHardwareDetected() && manager.hasEnrolledFingerprints();
    }

    @TargetApi(Build.VERSION_CODES.Q)
    private static boolean isAvailableQ(Activity activity) {
        BiometricManager manager = (BiometricManager) activity.getSystemService(Context.BIOMETRIC_SERVICE);
        return manager != null && manager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
    }

    @TargetApi(Build.VERSION_CODES.R)
    private static boolean isAvailableR(Activity activity) {
        BiometricManager manager = (BiometricManager) activity.getSystemService(Context.BIOMETRIC_SERVICE);
        return manager != null && manager.canAuthenticate(BiometricPolicy.allowedAuthenticators(Build.VERSION.SDK_INT))
                == BiometricManager.BIOMETRIC_SUCCESS;
    }

    @TargetApi(Build.VERSION_CODES.Q)
    private static String unavailableReasonQ(Activity activity) {
        BiometricManager manager = (BiometricManager) activity.getSystemService(Context.BIOMETRIC_SERVICE);
        return manager == null ? "生物识别当前不可用" : describeUnavailableStatus(manager.canAuthenticate());
    }

    @TargetApi(Build.VERSION_CODES.R)
    private static String unavailableReasonR(Activity activity) {
        BiometricManager manager = (BiometricManager) activity.getSystemService(Context.BIOMETRIC_SERVICE);
        return manager == null ? "生物识别当前不可用" : describeUnavailableStatus(
                manager.canAuthenticate(BiometricPolicy.allowedAuthenticators(Build.VERSION.SDK_INT)));
    }

    private static String describeUnavailableStatus(int status) {
        if (status == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE) return "该设备没有可用的生物识别硬件";
        if (status == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) return "请先在系统设置中录入人脸或指纹";
        if (status == BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE) return "生物识别当前不可用";
        return "生物识别当前不可用";
    }

    static void authenticate(final Activity activity, String subtitle, final Callback callback) {
        if (!isAvailable(activity)) {
            callback.onError(unavailableReason(activity));
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            authenticateModern(activity, subtitle, callback);
        } else {
            authenticateLegacy(activity, subtitle, callback);
        }
    }

    @TargetApi(Build.VERSION_CODES.P)
    private static void authenticateModern(final Activity activity, String subtitle, final Callback callback) {
        final boolean[] finished = {false};
        Executor executor = activity.getMainExecutor();
        BiometricPrompt.Builder builder = new BiometricPrompt.Builder(activity)
                .setTitle(BiometricPolicy.promptTitle())
                .setSubtitle(subtitle)
                .setDescription("用于解锁本机保存的 NAStool 连接信息")
                .setNegativeButton(BiometricPolicy.passwordFallback(), executor, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (!finished[0]) { finished[0] = true; callback.onCancel(); }
                    }
                });
        int allowedAuthenticators = BiometricPolicy.allowedAuthenticators(Build.VERSION.SDK_INT);
        if (allowedAuthenticators != 0) allowWeakAuthenticators(builder, allowedAuthenticators);
        final BiometricPrompt prompt = builder.build();
        prompt.authenticate(new CancellationSignal(), executor, new BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                if (!finished[0]) { finished[0] = true; callback.onSuccess(); }
            }

            @Override public void onAuthenticationError(int errorCode, CharSequence errString) {
                if (finished[0]) return;
                finished[0] = true;
                if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        || errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) callback.onCancel();
                else callback.onError(errString == null ? "生物识别验证失败" : errString.toString());
            }
        });
    }

    @TargetApi(Build.VERSION_CODES.R)
    private static void allowWeakAuthenticators(BiometricPrompt.Builder builder, int authenticators) {
        builder.setAllowedAuthenticators(authenticators);
    }

    @SuppressWarnings("deprecation")
    private static void authenticateLegacy(final Activity activity, String subtitle, final Callback callback) {
        final FingerprintManager manager = (FingerprintManager) activity.getSystemService(Activity.FINGERPRINT_SERVICE);
        final CancellationSignal signal = new CancellationSignal();
        final boolean[] finished = {false};

        LinearLayout content = AppTheme.column(activity);
        content.setPadding(AppTheme.dp(activity, 24), AppTheme.dp(activity, 8), AppTheme.dp(activity, 24), AppTheme.dp(activity, 10));
        TextView icon = AppTheme.text(activity, "◎", 42, AppTheme.CYAN, true);
        icon.setGravity(Gravity.CENTER);
        content.addView(icon, AppTheme.lp(-1, AppTheme.dp(activity, 62)));
        final TextView message = AppTheme.text(activity, subtitle + "\n\n请触摸指纹传感器", 14, AppTheme.TEXT, false);
        message.setGravity(Gravity.CENTER);
        content.addView(message, AppTheme.lp(-1, -2));

        final AlertDialog dialog = new com.cloudcoco.mteam.SuiteDialog.Builder(activity)
                .setTitle(BiometricPolicy.promptTitle())
                .setView(content)
                .setNegativeButton(BiometricPolicy.passwordFallback(), null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface ignored) {
                dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(new android.view.View.OnClickListener() {
                    @Override public void onClick(android.view.View v) {
                        if (!finished[0]) {
                            finished[0] = true;
                            signal.cancel();
                            dialog.dismiss();
                            callback.onCancel();
                        }
                    }
                });
            }
        });
        dialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override public void onCancel(DialogInterface ignored) {
                if (!finished[0]) { finished[0] = true; signal.cancel(); callback.onCancel(); }
            }
        });
        dialog.show();

        manager.authenticate(null, signal, 0, new FingerprintManager.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(FingerprintManager.AuthenticationResult result) {
                if (!finished[0]) {
                    finished[0] = true;
                    dialog.dismiss();
                    callback.onSuccess();
                }
            }

            @Override public void onAuthenticationFailed() {
                message.setText("未识别，请重试\n\n请触摸指纹传感器");
                message.setTextColor(AppTheme.DANGER);
            }

            @Override public void onAuthenticationError(int errorCode, CharSequence errString) {
                if (!finished[0]) {
                    finished[0] = true;
                    dialog.dismiss();
                    callback.onError(errString == null ? "指纹验证失败" : errString.toString());
                }
            }
        }, null);
    }
}
