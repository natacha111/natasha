package com.example.a24rp15916_exampractices;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.Executors;

public class SubmitActivity extends AppCompatActivity {
    private Uri selectedPdf;
    private String selectedName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_submit);
        setTitle("Submit print job");

        EditText title = findViewById(R.id.documentTitle);
        EditText pages = findViewById(R.id.pageCount);
        EditText copies = findViewById(R.id.copies);
        Spinner mode = findViewById(R.id.printMode);
        TextView fileName = findViewById(R.id.fileName);
        Button select = findViewById(R.id.selectPdf);
        Button submit = findViewById(R.id.submitJob);
        ProgressBar progress = findViewById(R.id.uploadProgress);

        mode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Black and white", "Colour"}));

        ActivityResultLauncher<String> picker =
                registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                    if (uri != null) {
                        selectedPdf = uri;
                        selectedName = getFileName(uri);
                        fileName.setText(selectedName);
                    }
                });

        select.setOnClickListener(view -> picker.launch("application/pdf"));
        submit.setOnClickListener(view -> {
            String documentTitle = title.getText().toString().trim();
            String pageText = pages.getText().toString().trim();
            String copyText = copies.getText().toString().trim();
            if (documentTitle.isEmpty() || pageText.isEmpty() || copyText.isEmpty() || selectedPdf == null) {
                Toast.makeText(this, "Complete all fields and select a PDF", Toast.LENGTH_LONG).show();
                return;
            }
            int pageCount;
            int copyCount;
            try {
                pageCount = Integer.parseInt(pageText);
                copyCount = Integer.parseInt(copyText);
            } catch (NumberFormatException error) {
                Toast.makeText(this, "Pages and copies must be numbers", Toast.LENGTH_SHORT).show();
                return;
            }
            if (pageCount < 1 || copyCount < 1) {
                Toast.makeText(this, "Pages and copies must be greater than zero", Toast.LENGTH_SHORT).show();
                return;
            }

            submit.setEnabled(false);
            progress.setVisibility(View.VISIBLE);
            Executors.newSingleThreadExecutor().execute(() -> {
                try {
                    File pdf = copySelectedPdf();
                    String printMode = mode.getSelectedItemPosition() == 0
                            ? "black_and_white" : "colour";
                    String token = getSharedPreferences("print_app", MODE_PRIVATE)
                            .getString("token", "");
                    ApiClient.ApiResult result = ApiClient.uploadPdf(
                            "requests.php", token, documentTitle, pageCount, copyCount, printMode, pdf);
                    pdf.delete();
                    runOnUiThread(() -> {
                        submit.setEnabled(true);
                        progress.setVisibility(View.GONE);
                        if (result.success) {
                            new AlertDialog.Builder(this)
                                    .setTitle("Submitted")
                                    .setMessage("Your print job was submitted successfully.")
                                    .setPositiveButton("OK", (dialog, which) -> finish())
                                    .show();
                        } else {
                            showApiError(result.body);
                        }
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        submit.setEnabled(true);
                        progress.setVisibility(View.GONE);
                        Toast.makeText(this, "Could not read the selected PDF", Toast.LENGTH_LONG).show();
                    });
                }
            });
        });
    }

    private String getFileName(Uri uri) {
        String name = uri.getLastPathSegment();
        return name == null ? "selected.pdf" : name;
    }

    private File copySelectedPdf() throws Exception {
        File file = new File(getCacheDir(), "selected_" + System.currentTimeMillis() + ".pdf");
        try (InputStream input = getContentResolver().openInputStream(selectedPdf);
             FileOutputStream output = new FileOutputStream(file)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
        return file;
    }

    private void showApiError(String body) {
        String message = "Submission failed";
        try {
            org.json.JSONObject json = new org.json.JSONObject(body);
            message = json.optString("error", message);
        } catch (Exception ignored) {}
        new AlertDialog.Builder(this)
                .setTitle("Submission")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }
}
