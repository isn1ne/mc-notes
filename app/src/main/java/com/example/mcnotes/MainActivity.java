package com.example.mcnotes;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.isn1ne.mcnotes.R;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "mcnotes_prefs";
    private static final String KEY_NOTE_TEXT = "note_text";

    private EditText noteInput;
    private Button btnSave;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        noteInput = findViewById(R.id.note_input);
        btnSave = findViewById(R.id.btn_save);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        noteInput.setText(prefs.getString(KEY_NOTE_TEXT, ""));

        btnSave.setOnClickListener(v -> {
            String text = noteInput.getText().toString();
            prefs.edit().putString(KEY_NOTE_TEXT, text).apply();
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
        }
                                  );
    }
}
