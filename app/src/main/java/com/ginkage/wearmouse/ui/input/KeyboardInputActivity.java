package com.ginkage.wearmouse.ui.input;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.ginkage.wearmouse.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

/** Simple UI for capturing keyboard text input on phones. */
public class KeyboardInputActivity extends AppCompatActivity {

    public static final String EXTRA_RESULT_TEXT = "com.ginkage.wearmouse.RESULT_TEXT";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_keyboard_input);

        TextInputEditText inputEditText = findViewById(R.id.input_text);
        MaterialButton submitButton = findViewById(R.id.submit_button);

        submitButton.setOnClickListener(
                v -> {
                    CharSequence text = inputEditText.getText();
                    Intent result = new Intent();
                    if (text != null) {
                        result.putExtra(EXTRA_RESULT_TEXT, text);
                    }
                    setResult(RESULT_OK, result);
                    finish();
                });
    }

    @Override
    public void onBackPressed() {
        setResult(RESULT_CANCELED);
        super.onBackPressed();
    }
}
