package com.yd.smssync.receiver;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.yd.smssync.common.Log2;

/** 占位实现：成为默认短信应用后，系统"新建短信"入口会走到这里。副机没卡，发不出去属正常。 */
public class ComposeActivity extends Activity {

    private EditText etTo;
    private EditText etBody;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(16 * getResources().getDisplayMetrics().density);
        ll.setPadding(p, p, p, p);
        setContentView(ll);

        TextView tip = new TextView(this);
        tip.setText("新建短信（本机若无 SIM 卡则无法发送）");
        tip.setTextSize(16);
        ll.addView(tip);

        etTo = new EditText(this);
        etTo.setHint("对方号码");
        etTo.setInputType(InputType.TYPE_CLASS_PHONE);
        ll.addView(etTo);

        etBody = new EditText(this);
        etBody.setHint("短信内容");
        etBody.setMinLines(3);
        ll.addView(etBody);

        Button send = new Button(this);
        send.setText("发送");
        send.setOnClickListener(v -> {
            try {
                SmsManager.getDefault().sendTextMessage(
                        etTo.getText().toString().trim(), null, etBody.getText().toString(), null, null);
                Toast.makeText(this, "已提交发送", Toast.LENGTH_SHORT).show();
                Log2.add("本机发送短信 → " + etTo.getText());
            } catch (Throwable t) {
                Toast.makeText(this, "发送失败：" + t, Toast.LENGTH_LONG).show();
            }
        });
        ll.addView(send);

        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        Uri u = intent.getData();
        if (u != null) {
            String s = u.getSchemeSpecificPart();
            if (s != null) {
                int q = s.indexOf('?');
                if (q >= 0) s = s.substring(0, q);
                if (!s.isEmpty()) etTo.setText(s);
            }
        }
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text != null) etBody.setText(text);
    }
}