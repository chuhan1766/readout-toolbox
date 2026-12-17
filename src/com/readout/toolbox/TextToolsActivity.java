package com.readout.toolbox;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * 文字工具箱：Base64、URL 编解码，MD5/SHA 摘要，字数统计，大小写，JSON 美化，去空行。
 * 全部本地计算，不联网、不需要任何权限。
 */
public class TextToolsActivity extends Activity {

    private EditText etInput;
    private TextView tvResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout content = Ui.column(this);
        content.addView(Ui.header(this, "文字工具箱"));

        TextView sub = Ui.tv(this, "全部在本机算，不联网。输入内容后点按钮，结果显示在下方，可复制。", 12, Ui.DIM);
        Ui.topMargin(this, sub, 6);
        content.addView(sub);

        // 输入
        LinearLayout inCard = Ui.card(this);
        inCard.addView(Ui.tv(this, "原文", 12, Ui.LABEL));
        etInput = new EditText(this);
        etInput.setHint("在这里粘贴或输入文字");
        etInput.setTextColor(Ui.TITLE);
        etInput.setHintTextColor(Ui.DIM);
        etInput.setTextSize(14);
        etInput.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        etInput.setBackground(null);
        etInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etInput.setMinLines(4);
        etInput.setPadding(0, Ui.dp(this, 8), 0, 0);
        inCard.addView(etInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(inCard);

        // 操作
        LinearLayout actCard = Ui.card(this);
        actCard.addView(Ui.tv(this, "操作", 12, Ui.LABEL));

        addButtonRow(actCard,
                new String[]{"Base64 编码", "Base64 解码"},
                new String[]{"b64e", "b64d"});
        addButtonRow(actCard,
                new String[]{"URL 编码", "URL 解码"},
                new String[]{"urle", "urld"});
        addButtonRow(actCard,
                new String[]{"MD5", "SHA-1", "SHA-256"},
                new String[]{"md5", "sha1", "sha256"});
        addButtonRow(actCard,
                new String[]{"字数统计", "JSON 美化"},
                new String[]{"count", "json"});
        addButtonRow(actCard,
                new String[]{"全大写", "全小写", "去空行"},
                new String[]{"upper", "lower", "noblank"});
        content.addView(actCard);

        // 结果
        LinearLayout outCard = Ui.card(this);
        LinearLayout head = Ui.rowLine(this);
        head.addView(Ui.tv(this, "结果", 12, Ui.LABEL),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button btnCopy = new Button(this);
        btnCopy.setText("复制");
        btnCopy.setAllCaps(false);
        btnCopy.setTextSize(12);
        btnCopy.setTextColor(Ui.ACCENT);
        btnCopy.setBackground(null);
        btnCopy.setPadding(0, 0, 0, 0);
        btnCopy.setMinWidth(0);
        btnCopy.setMinimumWidth(0);
        btnCopy.setOnClickListener(v -> copyResult());
        head.addView(btnCopy);
        outCard.addView(head);

        tvResult = Ui.tv(this, "还没有结果", 13, Ui.TEXT);
        tvResult.setTypeface(Typeface.MONOSPACE);
        tvResult.setTextIsSelectable(true);
        tvResult.setLineSpacing(Ui.dp(this, 3), 1f);
        Ui.topMargin(this, tvResult, 8);
        outCard.addView(tvResult);
        content.addView(outCard);

        setContentView(Ui.page(this, content));
    }

    private void addButtonRow(LinearLayout card, String[] labels, String[] ops) {
        LinearLayout row = Ui.rowLine(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 10);
        row.setLayoutParams(rlp);

        for (int i = 0; i < labels.length; i++) {
            final String op = ops[i];
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setAllCaps(false);
            b.setTextSize(13);
            b.setTextColor(Ui.TITLE);
            b.setBackground(Ui.rounded(this, Ui.CARD_ALT, 12, Ui.STROKE));
            b.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setOnClickListener(v -> apply(op));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            int gap = Ui.dp(this, 5);
            lp.setMargins(gap, 0, gap, 0);
            row.addView(b, lp);
        }
        card.addView(row);
    }

    // ---------------- 逻辑 ----------------

    private void apply(String op) {
        String in = etInput.getText() == null ? "" : etInput.getText().toString();
        if (in.trim().isEmpty()) {
            setResult("先在上面输入点内容。");
            return;
        }
        try {
            switch (op) {
                case "b64e":
                    setResult(Base64.encodeToString(in.getBytes("UTF-8"), Base64.NO_WRAP));
                    break;
                case "b64d":
                    setResult(new String(Base64.decode(in.trim(), Base64.DEFAULT), "UTF-8"));
                    break;
                case "urle":
                    setResult(URLEncoder.encode(in, "UTF-8"));
                    break;
                case "urld":
                    setResult(URLDecoder.decode(in, "UTF-8"));
                    break;
                case "md5":
                    setResult(digest("MD5", in));
                    break;
                case "sha1":
                    setResult(digest("SHA-1", in));
                    break;
                case "sha256":
                    setResult(digest("SHA-256", in));
                    break;
                case "count":
                    setResult(countText(in));
                    break;
                case "json":
                    setResult(prettyJson(in));
                    break;
                case "upper":
                    setResult(in.toUpperCase(Locale.ROOT));
                    break;
                case "lower":
                    setResult(in.toLowerCase(Locale.ROOT));
                    break;
                case "noblank":
                    setResult(in.replaceAll("(?m)^[ \t\u3000]*\r?\n", ""));
                    break;
                default:
                    break;
            }
        } catch (IllegalArgumentException e) {
            setResult("解码失败：内容不是合法的 Base64 或转义格式。");
        } catch (UnsupportedEncodingException e) {
            setResult("当前设备不支持 UTF-8，这是异常情况。");
        } catch (Exception e) {
            setResult("处理失败：" + e.getClass().getSimpleName());
        }
    }

    private String digest(String algo, String text) throws Exception {
        byte[] d = MessageDigest.getInstance(algo).digest(text.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder(d.length * 2);
        for (byte b : d) {
            String h = Integer.toHexString(b & 0xFF);
            if (h.length() == 1) {
                sb.append('0');
            }
            sb.append(h);
        }
        return sb.toString().toUpperCase(Locale.ROOT)
                + "\n\n（" + algo + "，输入按 UTF-8 编码计算）";
    }

    private String countText(String in) throws UnsupportedEncodingException {
        int chars = in.length();
        int noSpace = in.replaceAll("\\s", "").length();
        int han = 0;
        for (int i = 0; i < chars; i++) {
            char c = in.charAt(i);
            if (c >= 0x4E00 && c <= 0x9FA5) {
                han++;
            }
        }
        String[] words = in.trim().isEmpty() ? new String[0] : in.trim().split("\\s+");
        int lines = in.split("\r?\n", -1).length;
        int bytes = in.getBytes("UTF-8").length;

        return "字符数：" + chars
                + "\n去掉空白：" + noSpace
                + "\n汉字：" + han
                + "\n词数（按空格）：" + words.length
                + "\n行数：" + lines
                + "\nUTF-8 字节：" + bytes;
    }

    private String prettyJson(String in) {
        String t = in.trim();
        try {
            if (t.startsWith("[")) {
                return new JSONArray(t).toString(2);
            }
            return new JSONObject(t).toString(2);
        } catch (Exception e) {
            return "不是合法的 JSON。\n\n常见原因：多了或少了逗号、用了单引号、键名没加引号。";
        }
    }

    private void setResult(String text) {
        tvResult.setTextColor(Ui.TEXT);
        tvResult.setText(text);
    }

    private void copyResult() {
        String text = tvResult.getText().toString();
        if (text.isEmpty() || "还没有结果".equals(text)) {
            Toast.makeText(this, "还没有可复制的结果", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("读数工具箱", text));
            Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
        }
    }
}
