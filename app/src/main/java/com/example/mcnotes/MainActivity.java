package com.isn1ne.mcnotes;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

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

    private Spinner spinnerBooks;
    private Button btnNewBook;
    private Button btnDeleteBook;
    private TextView tvBookTitle;
    private EditText noteInput;
    private Button btnPrevPage;
    private TextView tvPageIndicator;
    private Button btnAddPage;
    private Button btnNextPage;
    private Button btnSave;

    private SharedPreferences prefs;
    private final List<Book> books = new ArrayList<>();
    private ArrayAdapter<String> spinnerAdapter;

    private int activeBookIndex = 0;
    private boolean isUpdatingUi = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        spinnerBooks = findViewById(R.id.spinner_books);
        btnNewBook = findViewById(R.id.btn_new_book);
        btnDeleteBook = findViewById(R.id.btn_delete_book);
        tvBookTitle = findViewById(R.id.tv_book_title);
        noteInput = findViewById(R.id.note_input);
        btnPrevPage = findViewById(R.id.btn_prev_page);
        tvPageIndicator = findViewById(R.id.tv_page_indicator);
        btnAddPage = findViewById(R.id.btn_add_page);
        btnNextPage = findViewById(R.id.btn_next_page);
        btnSave = findViewById(R.id.btn_save);

        loadBooks();
        setupSpinner();
        setupListeners();
        renderCurrentState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveCurrentInputToModel();
        persistBooks();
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

    private void setupSpinner() {
        spinnerAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                getBookTitles()
        );
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerBooks.setAdapter(spinnerAdapter);
    }

    private void refreshSpinnerTitles() {
        isUpdatingUi = true;
        spinnerAdapter.clear();
        spinnerAdapter.addAll(getBookTitles());
        spinnerAdapter.notifyDataSetChanged();
        if (activeBookIndex >= 0 && activeBookIndex < books.size()) {
            spinnerBooks.setSelection(activeBookIndex, false);
        }
        isUpdatingUi = false;
    }

    private List<String> getBookTitles() {
        List<String> titles = new ArrayList<>();
        for (Book b : books) {
            titles.add(b.title);
        }
        return titles;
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
        spinnerBooks.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (isUpdatingUi || position == activeBookIndex) {
                    return;
                }
                saveCurrentInputToModel();
                activeBookIndex = position;
                persistBooks();
                renderCurrentState();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        btnNewBook.setOnClickListener(v -> showCreateBookDialog());

        btnDeleteBook.setOnClickListener(v -> confirmDeleteBook());

        btnPrevPage.setOnClickListener(v -> {
            saveCurrentInputToModel();
            Book book = getCurrentBook();
            if (book.currentPage > 0) {
                book.currentPage--;
                persistBooks();
                renderCurrentState();
            }
        });

        btnNextPage.setOnClickListener(v -> {
            saveCurrentInputToModel();
            Book book = getCurrentBook();
            if (book.currentPage < book.pages.size() - 1) {
                book.currentPage++;
                persistBooks();
                renderCurrentState();
            }
        });

        btnAddPage.setOnClickListener(v -> {
            saveCurrentInputToModel();
            Book book = getCurrentBook();
            book.pages.add("");
            book.currentPage = book.pages.size() - 1;
            persistBooks();
            renderCurrentState();
            Toast.makeText(this, "Page added", Toast.LENGTH_SHORT).show();
        });

        btnSave.setOnClickListener(v -> {
            saveCurrentInputToModel();
            persistBooks();
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
        });
    }

    private void showCreateBookDialog() {
        saveCurrentInputToModel();

        EditText input = new EditText(this);
        input.setHint("Book title");
        input.setSingleLine(true);

        new AlertDialog.Builder(this)
                .setTitle("New Book")
                .setView(input)
                .setPositiveButton("Create", (dialog, which) -> {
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
                    refreshSpinnerTitles();
                    renderCurrentState();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteBook() {
        saveCurrentInputToModel();
        Book current = getCurrentBook();

        new AlertDialog.Builder(this)
                .setTitle("Delete Book")
                .setMessage("Delete \"" + current.title + "\"?")
                .setPositiveButton("Delete", (dialog, which) -> {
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
                    refreshSpinnerTitles();
                    renderCurrentState();
                    Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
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

        if (spinnerBooks.getSelectedItemPosition() != activeBookIndex) {
            spinnerBooks.setSelection(activeBookIndex, false);
        }

        tvBookTitle.setText(book.title);
        noteInput.setText(book.pages.get(book.currentPage));
        tvPageIndicator.setText("Page " + (book.currentPage + 1) + " / " + book.pages.size());

        btnPrevPage.setEnabled(book.currentPage > 0);
        btnNextPage.setEnabled(book.currentPage < book.pages.size() - 1);
        isUpdatingUi = false;
    }
}
