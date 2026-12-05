package com.isn1ne.mcnotes;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.res.ResourcesCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "mcnotes_books_v1";
    private static final String KEY_BOOKS_JSON = "books_json";
    private static final String KEY_LAST_BOOK_ID = "last_book_id";

    private static class Book {
        final String id;
        String title;
        final List<String> pages;
        int currentPage;

        Book(String id, String title, List<String> pages, int currentPage) {
            this.id = id;
            this.title = title;
            this.pages = pages.isEmpty() ? new ArrayList<>(List.of("")) : pages;
            this.currentPage = Math.max(0, Math.min(currentPage, this.pages.size() - 1));
        }
    }

    private ImageView ivBookIcon;
    private Button btnOpenBooksMenu;
    private Button btnNewBook;
    private Button btnDeletePage;
    private View pageContainer;
    private TextView tvBookTitle;
    private EditText noteInput;
    private ImageButton btnPrevPage;
    private TextView tvPageIndicator;
    private Button btnAddPage;
    private ImageButton btnNextPage;

    private SharedPreferences prefs;
    private final List<Book> books = new ArrayList<>();
    private Typeface mcTypeface;

    private SoundPool soundPool;
    private int clickSoundId = 0;
    private int pageSoundId = 0;
    private boolean soundsLoaded = false;

    private int activeBookIndex = 0;
    private boolean isUpdatingUi = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        mcTypeface = loadCustomFont();
        initSounds();

        ivBookIcon = findViewById(R.id.iv_book_icon);
        btnOpenBooksMenu = findViewById(R.id.btn_open_books_menu);
        btnNewBook = findViewById(R.id.btn_new_book);
        pageContainer = findViewById(R.id.page_container);
        tvBookTitle = findViewById(R.id.tv_book_title);
        noteInput = findViewById(R.id.note_input);
        btnPrevPage = findViewById(R.id.btn_prev_page);
        tvPageIndicator = findViewById(R.id.tv_page_indicator);
        btnAddPage = findViewById(R.id.btn_add_page);
        btnNextPage = findViewById(R.id.btn_next_page);
        btnDeletePage = findViewById(R.id.btn_delete_page);
        

        disablePixelFiltering(ivBookIcon.getDrawable());
        disablePixelFiltering(pageContainer.getBackground());
        disablePixelFiltering(btnPrevPage.getDrawable());
        disablePixelFiltering(btnNextPage.getDrawable());

        applyFontToViewTree(findViewById(android.R.id.content));

        loadBooks();
        setupListeners();
        renderCurrentState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveCurrentInputToModel();
        persistBooks();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (soundPool != null) {
            soundPool.release();
            soundPool = null;
        }
    }

    private void initSounds() {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        soundPool = new SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(attrs)
                .build();

        soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            if (status == 0) {
                soundsLoaded = true;
            }
        });

        int clickResId = findRawResourceByCandidates(
                "minecraft_click", "click", "button_click", "btn_click", "ui_click"
        );
        int pageResId = findRawResourceByCandidates(
                "page_flip_sound", "page_turn", "page_flip", "book_page", "page"
        );

        List<Integer> allRawIds = getAllRawResourceIds();
        if (clickResId == 0 && !allRawIds.isEmpty()) {
            clickResId = allRawIds.get(0);
        }
        if (pageResId == 0 && allRawIds.size() > 1) {
            for (int id : allRawIds) {
                if (id != clickResId) {
                    pageResId = id;
                    break;
                }
            }
        } else if (pageResId == 0) {
            pageResId = clickResId;
        }

        if (clickResId != 0) {
            clickSoundId = soundPool.load(this, clickResId, 1);
        }
        if (pageResId != 0) {
            pageSoundId = soundPool.load(this, pageResId, 1);
        }
    }

    private int findRawResourceByCandidates(String... names) {
        for (String name : names) {
            int id = getResources().getIdentifier(name, "raw", getPackageName());
            if (id != 0) {
                return id;
            }
        }
        return 0;
    }

    private List<Integer> getAllRawResourceIds() {
        List<Integer> ids = new ArrayList<>();
        try {
            Field[] fields = R.raw.class.getFields();
            for (Field f : fields) {
                ids.add(f.getInt(null));
            }
        } catch (Throwable ignored) {
        }
        return ids;
    }

    private void playButtonSound() {
        if (soundPool != null && soundsLoaded && clickSoundId != 0) {
            soundPool.play(clickSoundId, 1.0f, 1.0f, 2, 0, 1.0f);
        }
    }

    private void playPageTurnSound() {
        if (soundPool != null && soundsLoaded && pageSoundId != 0) {
            soundPool.play(pageSoundId, 1.0f, 1.0f, 1, 0, 1.0f);
        }
    }

    private Typeface loadCustomFont() {
        int namedFontId = getResources().getIdentifier("mc_font", "font", getPackageName());
        if (namedFontId != 0) {
            Typeface tf = ResourcesCompat.getFont(this, namedFontId);
            if (tf != null) {
                return tf;
            }
        }
        try {
            Field[] fields = R.font.class.getFields();
            for (Field f : fields) {
                int id = f.getInt(null);
                Typeface tf = ResourcesCompat.getFont(this, id);
                if (tf != null) {
                    return tf;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void applyFontToViewTree(@Nullable View root) {
        if (root == null || mcTypeface == null) {
            return;
        }
        if (root instanceof TextView) {
            ((TextView) root).setTypeface(mcTypeface);
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyFontToViewTree(group.getChildAt(i));
            }
        }
    }

    private void disablePixelFiltering(@Nullable Drawable drawable) {
        if (drawable instanceof BitmapDrawable) {
            BitmapDrawable bd = (BitmapDrawable) drawable;
            bd.setFilterBitmap(false);
            bd.setDither(false);
        }
    }

    private void loadBooks() {
        books.clear();
        String raw = prefs.getString(KEY_BOOKS_JSON, null);
        String savedBookId = prefs.getString(KEY_LAST_BOOK_ID, null);

        if (raw != null) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    String id = obj.optString("id", UUID.randomUUID().toString());
                    String title = obj.optString("title", "Untitled Book");
                    int pageIdx = obj.optInt("currentPage", 0);

                    List<String> pageList = new ArrayList<>();
                    JSONArray pagesArr = obj.optJSONArray("pages");
                    if (pagesArr != null) {
                        for (int p = 0; p < pagesArr.length(); p++) {
                            pageList.add(pagesArr.optString(p, ""));
                        }
                    }
                    books.add(new Book(id, title, pageList, pageIdx));
                }
            } catch (JSONException ignored) {
                books.clear();
            }
        }

        if (books.isEmpty()) {
            List<String> initialPages = new ArrayList<>();
            initialPages.add("");
            books.add(new Book(UUID.randomUUID().toString(), "First Book", initialPages, 0));
        }

        activeBookIndex = 0;
        if (savedBookId != null) {
            for (int i = 0; i < books.size(); i++) {
                if (savedBookId.equals(books.get(i).id)) {
                    activeBookIndex = i;
                    break;
                }
            }
        }
    }

    private void persistBooks() {
        JSONArray arr = new JSONArray();
        for (Book book : books) {
            JSONObject obj = new JSONObject();
            JSONArray pagesArr = new JSONArray();
            for (String pageText : book.pages) {
                pagesArr.put(pageText);
            }
            try {
                obj.put("id", book.id);
                obj.put("title", book.title);
                obj.put("currentPage", book.currentPage);
                obj.put("pages", pagesArr);
                arr.put(obj);
            } catch (JSONException ignored) {
            }
        }

        SharedPreferences.Editor editor = prefs.edit().putString(KEY_BOOKS_JSON, arr.toString());
        if (!books.isEmpty() && activeBookIndex >= 0 && activeBookIndex < books.size()) {
            editor.putString(KEY_LAST_BOOK_ID, books.get(activeBookIndex).id);
        }
        editor.apply();
    }
private void handlePageOverflowIfNeeded() {
    int availableHeight = noteInput.getHeight() - noteInput.getPaddingTop() - noteInput.getPaddingBottom();
    if (availableHeight <= 0 || noteInput.getLayout() == null) {
        return;
    }
    String fullText = noteInput.getText().toString();
    if (TextUtils.isEmpty(fullText)) {
        return;
    }

    int lineCount = noteInput.getLineCount();
    int lastVisibleLine = -1;
    for (int i = 0; i < lineCount; i++) {
        if (noteInput.getLayout().getLineBottom(i) <= availableHeight) {
            lastVisibleLine = i;
        } else {
            break;
        }
    }

    if (lastVisibleLine >= 0 && lastVisibleLine < lineCount - 1) {
        int splitOffset = noteInput.getLayout().getLineStart(lastVisibleLine + 1);
        if (splitOffset > 0 && splitOffset < fullText.length()) {
            String currentPageText = fullText.substring(0, splitOffset);
            String overflowText = fullText.substring(splitOffset);

            Book book = getCurrentBook();
            book.pages.set(book.currentPage, currentPageText);

            int nextPageIndex = book.currentPage + 1;
            if (nextPageIndex < book.pages.size()) {
                String existingNext = book.pages.get(nextPageIndex);
                book.pages.set(nextPageIndex, overflowText + existingNext);
            } else {
                book.pages.add(overflowText);
            }

            book.currentPage = nextPageIndex;
            persistBooks();
            renderCurrentState();
            noteInput.setSelection(Math.min(overflowText.length(), noteInput.getText().length()));
        }
    }
}

private void confirmDeleteCurrentPage() {
    saveCurrentInputToModel();
    Book book = getCurrentBook();
    if (book.pages.size() <= 1) {
        book.pages.set(0, "");
        book.currentPage = 0;
        persistBooks();
        renderCurrentState();
        Toast.makeText(this, "Page cleared", Toast.LENGTH_SHORT).show();
        return;
    }

    new AlertDialog.Builder(this)
            .setTitle("Delete Page")
            .setMessage("Delete page " + (book.currentPage + 1) + "?")
            .setPositiveButton("Delete", (d, which) -> {
                playButtonSound();
                book.pages.remove(book.currentPage);
                if (book.currentPage >= book.pages.size()) {
                    book.currentPage = book.pages.size() - 1;
                }
                persistBooks();
                renderCurrentState();
                Toast.makeText(this, "Page deleted", Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("Cancel", (d, which) -> playButtonSound())
            .sh
        ow();
}
    private Book getCurrentBook() {
        if (books.isEmpty()) {
            List<String> p = new ArrayList<>();
            p.add("");
            books.add(new Book(UUID.randomUUID().toString(), "First Book", p, 0));
            activeBookIndex = 0;
        }
        if (activeBookIndex < 0 || activeBookIndex >= books.size()) {
            activeBookIndex = 0;
        }
        return books.get(activeBookIndex);
    }

    private void saveCurrentInputToModel() {
        if (isUpdatingUi || books.isEmpty()) {
            return;
        }
        Book book = getCurrentBook();
        while (book.pages.size() <= book.currentPage) {
            book.pages.add("");
        }
        book.pages.set(book.currentPage, noteInput.getText().toString());
    }

    private void setupListeners() {
        btnOpenBooksMenu.setOnClickListener(v -> {
            playButtonSound();
            showBooksMenuDialog();
        });

        btnNewBook.setOnClickListener(v -> {
            playButtonSound();
            showCreateBookDialog(null);
        });

        btnDeletePage.setOnClickListener(v -> {
    playButtonSound();
    confirmDeleteCurrentPage();
});

noteInput.addTextChangedListener(new TextWatcher() {
    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {
    }

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {
        if (isUpdatingUi) {
            return;
        }
        handlePageOverflowIfNeeded();
        saveCurrentInputToModel();
        persistBooks();
    }

    @Override
    public void afterTextChanged(Editable s) {
    }

});

        btnPrevPage.setOnClickListener(v -> {
            playButtonSound();
            saveCurrentInputToModel();
            Book book = getCurrentBook();
            if (book.currentPage > 0) {
                playPageTurnSound();
                book.currentPage--;
                persistBooks();
                renderCurrentState();
            }
        });

        btnNextPage.setOnClickListener(v -> {
            playButtonSound();
            saveCurrentInputToModel();
            Book book = getCurrentBook();
            if (book.currentPage < book.pages.size() - 1) {
                playPageTurnSound();
                book.currentPage++;
                persistBooks();
                renderCurrentState();
            }
        });

        btnAddPage.setOnClickListener(v -> {
            playButtonSound();
            saveCurrentInputToModel();
            Book book = getCurrentBook();
            book.pages.add("");
            book.currentPage = book.pages.size() - 1;
            persistBooks();
            renderCurrentState();
            Toast.makeText(this, "Page added", Toast.LENGTH_SHORT).show();
        });

    }

    private void showBooksMenuDialog() {
        saveCurrentInputToModel();

        View menuView = LayoutInflater.from(this).inflate(R.layout.dialog_books_menu, null, false);
        disablePixelFiltering(menuView.getBackground());
        applyFontToViewTree(menuView);

        EditText etSearch = menuView.findViewById(R.id.et_search_books);
        ListView listView = menuView.findViewById(R.id.lv_books_list);
        Button btnMenuNewBook = menuView.findViewById(R.id.btn_menu_new_book);
        Button btnMenuClose = menuView.findViewById(R.id.btn_menu_close);
        Button btnMenuDeleteBook = menuView.findViewById(R.id.btn_menu_delete_book);
        final int[] selectedMenuIndex = {activeBookIndex};
        
        List<Integer> filteredIndices = new ArrayList<>();
        List<String> filteredLabels = new ArrayList<>();

        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this,
                android.R.layout.simple_list_item_1,
                filteredLabels
        ) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                View row = super.getView(position, convertView, parent);
                if (row instanceof TextView) {
                    TextView tv = (TextView) row;
                    tv.setTextColor(0xFFFFFFFF);
                    if (mcTypeface != null) {
                        tv.setTypeface(mcTypeface);
                    }
                }
                return row;
            }
        };
        listView.setAdapter(adapter);

        Runnable rebuildList = () -> {
            String query = etSearch.getText().toString().trim().toLowerCase();
            filteredIndices.clear();
            filteredLabels.clear();
            for (int i = 0; i < books.size(); i++) {
                Book b = books.get(i);
                String prefix = (i == activeBookIndex) ? "> " : "";
                String label = prefix + b.title + " (" + b.pages.size() + "p)";
                if (TextUtils.isEmpty(query) || b.title.toLowerCase().contains(query)) {
                    filteredIndices.add(i);
                    filteredLabels.add(label);
                }
            }
            adapter.notifyDataSetChanged();
        };
            if (!filteredIndices.contains(selectedMenuIndex[0])) {
                selectedMenuIndex[0] = filteredIndices.isEmpty() ? -1 : filteredIndices.get(0);
            }
        
        rebuildList.run();
        btnMenuDeleteBook.setOnClickListener(v -> {
            playButtonSound();
            if (!books.isEmpty()) {
                int targetIndex = (selectedMenuIndex[0] >= 0 && selectedMenuIndex[0] < books.size())
                        ? selectedMenuIndex[0]
                        : activeBookIndex;
                activeBookIndex = targetIndex;
                confirmDeleteBook(() -> {
                    selectedMenuIndex[0] = activeBookIndex;
                    rebuildList.run();
                });
            }
        });
        
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(menuView)
                .create();

        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                View decor = dialog.getWindow().getDecorView();
                View parentPanel = decor.findViewById(androidx.appcompat.R.id.parentPanel);
                if (parentPanel != null) {
                    parentPanel.setBackgroundColor(Color.TRANSPARENT);
                }
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                rebuildList.run();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < filteredIndices.size()) {
                                selectedMenuIndex[0] = filteredIndices.get(position);
                playButtonSound();
                activeBookIndex = filteredIndices.get(position);
                persistBooks();
                renderCurrentState();
                dialog.dismiss();
            }
        });

        btnMenuNewBook.setOnClickListener(v -> {
            playButtonSound();
            showCreateBookDialog(rebuildList);
        });

        btnMenuClose.setOnClickListener(v -> {
            playButtonSound();
            dialog.dismiss();
        });

        dialog.show();
    }

    private void showCreateBookDialog(@Nullable Runnable onCreatedCallback) {
        saveCurrentInputToModel();

        EditText input = new EditText(this);
        input.setHint("Book title");
        input.setSingleLine(true);
        if (mcTypeface != null) {
            input.setTypeface(mcTypeface);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("New Book")
                .setView(input)
                .setPositiveButton("Create", (d, which) -> {
                    playButtonSound();
                    String title = input.getText().toString().trim();
                    if (TextUtils.isEmpty(title)) {
                        title = "Book " + (books.size() + 1);
                    }
                    List<String> pages = new ArrayList<>();
                    pages.add("");
                    Book created = new Book(UUID.randomUUID().toString(), title, pages, 0);
                    books.add(created);
                    activeBookIndex = books.size() - 1;
                    persistBooks();
                    renderCurrentState();
                    if (onCreatedCallback != null) {
                        onCreatedCallback.run();
                    }
                })
                .setNegativeButton("Cancel", (d, which) -> playButtonSound())
                .create();

        dialog.show();
        applyFontToViewTree(dialog.findViewById(android.R.id.content));
    }

    private void confirmDeleteBook(@Nullable Runnable onDeletedCallback) {
        saveCurrentInputToModel();
        Book current = getCurrentBook();

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Delete Book")
                .setMessage("Delete \"" + current.title + "\"?")
                .setPositiveButton("Delete", (d, which) -> {
                    playButtonSound();
                    books.remove(activeBookIndex);
                    if (books.isEmpty()) {
                        List<String> pages = new ArrayList<>();
                        pages.add("");
                        books.add(new Book(UUID.randomUUID().toString(), "First Book", pages, 0));
                        activeBookIndex = 0;
                    } else if (activeBookIndex >= books.size()) {
                        activeBookIndex = books.size() - 1;
                    }
                    persistBooks();
                    renderCurrentState();
                                        if (onDeletedCallback != null) {
                        onDeletedCallback.run();
                    }
                    Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", (d, which) -> playButtonSound())
                .create();

        dialog.show();
        applyFontToViewTree(dialog.findViewById(android.R.id.content));
    }

    private void renderCurrentState() {
        isUpdatingUi = true;
        Book book = getCurrentBook();
        if (book.currentPage < 0) {
            book.currentPage = 0;
        }
        if (book.currentPage >= book.pages.size()) {
            book.currentPage = book.pages.size() - 1;
        }

        tvBookTitle.setText(book.title);
        noteInput.setText(book.pages.get(book.currentPage));
        tvPageIndicator.setText("Page " + (book.currentPage + 1) + " / " + book.pages.size());

        btnPrevPage.setEnabled(book.currentPage > 0);
        btnNextPage.setEnabled(book.currentPage < book.pages.size() - 1);
        btnPrevPage.setAlpha(book.currentPage > 0 ? 1.0f : 0.45f);
        btnNextPage.setAlpha(book.currentPage < book.pages.size() - 1 ? 1.0f : 0.45f);
        isUpdatingUi = false;
   
    }
}
