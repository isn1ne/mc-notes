package com.example.mcnotes;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private EditText noteInput;
    private Button btnSave;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        noteInput = findViewById(R.id.note_input);
        btnSave = findViewById(R.id.btn_save);

        SharedPreferences prefs = getSharedPreferences("MCNotesPrefs", Context.MODE_PRIVATE);
        noteInput.setText(prefs.getString("saved_note", ""));

        btnSave.setOnClickListener(v -> {
            String text = noteInput.getText().toString();
            prefs.edit().putString("saved_note", text).apply();

            updateAllWidgets();
            Toast.makeText(this, "Заметка сохранена", Toast.LENGTH_SHORT).show();
        });
    }

    private void updateAllWidgets() {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        ComponentName widgetComponent = new ComponentName(this, SignWidgetProvider.class);
        int[] widgetIds = manager.getAppWidgetIds(widgetComponent);

        if (widgetIds != null && widgetIds.length > 0) {
            Intent updateIntent = new Intent(this, SignWidgetProvider.class);
            updateIntent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            updateIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, widgetIds);
            sendBroadcast(updateIntent);
      
        }
    }
}
