package com.readout.toolbox;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** 手电筒 + 屏幕测试入口 */
public class FlashlightActivity extends Activity {

    private CameraManager cameraManager;
    private String cameraId;
    private Switch swTorch;
    private TextView tvStatus;
    private boolean changingProgrammatically = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "手电筒"));

        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.rowLine(this);
        TextView label = Ui.tv(this, "闪光灯", 15, Ui.TITLE);
        label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label);
        swTorch = new Switch(this);
        row.addView(swTorch);
        card.addView(row);

        tvStatus = Ui.tv(this, "正在检测闪光灯…", 12, Ui.DIM);
        Ui.topMargin(this, tvStatus, 8);
        card.addView(tvStatus);
        root.addView(card);

        LinearLayout testCard = Ui.card(this);
        testCard.addView(Ui.tv(this, "屏幕测试", 14, Ui.TITLE));
        TextView desc = Ui.tv(this, "纯色全屏轮播，检查坏点、漏光、色彩均匀度。点击屏幕换色，返回键退出。", 11, Ui.DIM);
        Ui.topMargin(this, desc, 6);
        testCard.addView(desc);
        Button btn = new Button(this);
        btn.setText("开始测试");
        btn.setAllCaps(false);
        Ui.topMargin(this, btn, 12);
        btn.setOnClickListener(v -> startActivity(new Intent(this, ScreenTestActivity.class)));
        testCard.addView(btn);
        root.addView(testCard);

        setContentView(Ui.page(this, root));

        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        findTorchCamera();

        swTorch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (changingProgrammatically) {
                return;
            }
            setTorch(isChecked);
        });
    }

    private void findTorchCamera() {
        if (cameraManager == null) {
            tvStatus.setText("这台设备没有相机服务");
            swTorch.setEnabled(false);
            return;
        }
        try {
            String[] ids = cameraManager.getCameraIdList();
            for (String id : ids) {
                android.hardware.camera2.CameraCharacteristics ch =
                        cameraManager.getCameraCharacteristics(id);
                Boolean hasFlash = ch.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = ch.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING);
                if (hasFlash != null && hasFlash
                        && facing != null
                        && facing == android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK) {
                    cameraId = id;
                    break;
                }
            }
        } catch (Exception e) {
            cameraId = null;
        }
        if (cameraId == null) {
            tvStatus.setText("没找到可用的闪光灯");
            swTorch.setEnabled(false);
        } else {
            tvStatus.setText("闪光灯可用，拨动开关即可点亮");
        }
    }

    private void setTorch(boolean on) {
        if (cameraId == null) {
            return;
        }
        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
            return;
        }
        try {
            cameraManager.setTorchMode(cameraId, on);
            tvStatus.setText(on ? "闪光灯已点亮" : "闪光灯已关闭");
        } catch (CameraAccessException | IllegalArgumentException | SecurityException e) {
            tvStatus.setText("操作失败：" + e.getClass().getSimpleName());
            Toast.makeText(this, "闪光灯不可用", Toast.LENGTH_SHORT).show();
            changingProgrammatically = true;
            swTorch.setChecked(false);
            changingProgrammatically = false;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1 && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            setTorch(true);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraId != null && swTorch != null && swTorch.isChecked()) {
            try {
                cameraManager.setTorchMode(cameraId, false);
            } catch (Exception ignored) {
            }
        }
    }
}