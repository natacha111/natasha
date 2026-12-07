package com.example.a24rp15916_exampractices;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.concurrent.Executors;

public class JobsActivity extends AppCompatActivity {
    private String token;
    private String role;
    private LinearLayout container;
    private ProgressBar progress;
    private boolean history;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_jobs);
        setTitle("Print jobs");

        SharedPreferences preferences = getSharedPreferences("print_app", MODE_PRIVATE);
        token = preferences.getString("token", "");
        role = preferences.getString("role", "");
        history = getIntent().getBooleanExtra("history", false);
        container = findViewById(R.id.jobsContainer);
        progress = findViewById(R.id.jobsProgress);
        TextView title = findViewById(R.id.jobsTitle);
        title.setText(history ? "Cancelled jobs" : ("staff_requester".equals(role) ? "My print jobs" : "Active jobs"));
        loadJobs();
    }

    private void loadJobs() {
        progress.setVisibility(View.VISIBLE);
        container.removeAllViews();
        Executors.newSingleThreadExecutor().execute(() -> {
            String path = history ? "requests.php?history=1" : "requests.php";
            if ("print_operator".equals(role) && !history) {
                path = "requests.php";
            }
            ApiClient.ApiResult result = ApiClient.get(path, token);
            runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (!result.success) {
                    Toast.makeText(this, responseMessage(result.body, "Could not load jobs"),
                            Toast.LENGTH_LONG).show();
                    return;
                }
                try {
                    JSONArray requests = new JSONObject(result.body).getJSONArray("requests");
                    if (requests.length() == 0) {
                        addEmptyState();
                        return;
                    }
                    for (int i = 0; i < requests.length(); i++) {
                        addJobCard(requests.getJSONObject(i));
                    }
                } catch (Exception error) {
                    Toast.makeText(this, "Invalid server response", Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void addEmptyState() {
        TextView empty = new TextView(this);
        empty.setText(history
                ? "No cancelled jobs yet."
                : "No print jobs yet. Submit a PDF print request to see it here.");
        empty.setTextColor(getColor(R.color.text_secondary));
        empty.setTextSize(16);
        empty.setGravity(android.view.Gravity.CENTER);
        empty.setPadding(32, 48, 32, 48);
        container.addView(empty);
    }

    private void addJobCard(JSONObject job) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (18 * getResources().getDisplayMetrics().density);
        card.setPadding(padding, padding, padding, padding);
        card.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        int margin = (int) (6 * getResources().getDisplayMetrics().density);
        params.setMargins(margin, margin, margin, margin);
        card.setLayoutParams(params);

        TextView jobTitle = new TextView(this);
        jobTitle.setText(job.optString("document_title", "Untitled job"));
        jobTitle.setTextColor(getColor(R.color.text_primary));
        jobTitle.setTextSize(18);
        jobTitle.setTypeface(null, Typeface.BOLD);
        card.addView(jobTitle);

        TextView details = new TextView(this);
        String mode = job.optString("print_mode").equals("colour") ? "Colour" : "Black and white";
        details.setText("JOB #" + job.optInt("request_id") + "\n"
                + ("print_operator".equals(role)
                    ? "Requester: " + job.optString("requester_name") + "\n" : "")
                + job.optInt("page_count") + " pages  \u2022  " + job.optInt("copies")
                + " copies\n" + mode
                + (job.optString("created_at").isEmpty() ? "" : "\nSubmitted: " + job.optString("created_at")));
        details.setTextColor(getColor(R.color.text_primary));
        details.setTextSize(15);
        details.setLineSpacing(3, 1f);
        details.setCompoundDrawablePadding(8);
        details.setTypeface(null, Typeface.NORMAL);
        card.addView(details);

        int id = job.optInt("request_id");
        String status = job.optString("status");
        TextView statusBadge = new TextView(this);
        statusBadge.setText(displayStatus(status).toUpperCase(java.util.Locale.ROOT));
        statusBadge.setTextSize(12);
        statusBadge.setTypeface(null, Typeface.BOLD);
        statusBadge.setTextColor(statusColor(status));
        statusBadge.setPadding(12, 6, 12, 6);
        GradientDrawable badgeBackground = new GradientDrawable();
        badgeBackground.setColor(statusBackground(status));
        badgeBackground.setCornerRadius(24);
        statusBadge.setBackground(badgeBackground);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeParams.topMargin = (int) (10 * getResources().getDisplayMetrics().density);
        card.addView(statusBadge, badgeParams);

        Button pdf = new Button(this);
        pdf.setText("View uploaded PDF");
        pdf.setOnClickListener(view -> openPdf(id));
        card.addView(pdf);

        if ("staff_requester".equals(role) && !history) {
            if ("pending".equals(status)) {
                Button edit = new Button(this);
                edit.setText("Edit job");
                edit.setOnClickListener(view -> showEditDialog(job));
                card.addView(edit);
            }
            if ("pending".equals(status)) {
                Button cancel = new Button(this);
                cancel.setText("Cancel job");
                cancel.setOnClickListener(view -> confirmCancel(id));
                card.addView(cancel);
            }
        }
        if ("print_operator".equals(role) && !history) {
            if ("pending".equals(status)) {
                Button start = new Button(this);
                start.setText("Start processing");
                start.setOnClickListener(view -> updateStatus(id, "in_progress"));
                card.addView(start);
            } else if ("in_progress".equals(status)) {
                Button ready = new Button(this);
                ready.setText("Mark as ready");
                ready.setOnClickListener(view -> updateStatus(id, "ready"));
                card.addView(ready);
            }
        }
        container.addView(card);
    }

    private String displayStatus(String status) {
        switch (status) {
            case "pending": return "Pending";
            case "in_progress": return "In progress";
            case "ready": return "Ready";
            case "cancelled": return "Cancelled";
            default: return status;
        }
    }

    private int statusColor(String status) {
        switch (status) {
            case "pending": return getColor(R.color.warning);
            case "in_progress": return getColor(R.color.primary);
            case "ready": return getColor(R.color.success);
            case "cancelled": return getColor(R.color.danger);
            default: return getColor(R.color.text_secondary);
        }
    }

    private int statusBackground(String status) {
        switch (status) {
            case "pending": return 0xFFFFF1D9;
            case "in_progress": return 0xFFE2F2F6;
            case "ready": return 0xFFE3F4EA;
            case "cancelled": return 0xFFF9E6E6;
            default: return 0xFFEAF0F2;
        }
    }

    private void openPdf(int requestId) {
        progress.setVisibility(View.VISIBLE);
        Executors.newSingleThreadExecutor().execute(() -> {
            File directory = new File(getCacheDir(), "pdf");
            if (!directory.exists() && !directory.mkdirs()) {
                runOnUiThread(() -> {
                    progress.setVisibility(View.GONE);
                    Toast.makeText(this, "Could not prepare PDF viewer", Toast.LENGTH_LONG).show();
                });
                return;
            }
            File pdf = new File(directory, "print-job-" + requestId + ".pdf");
            ApiClient.ApiResult result = ApiClient.downloadPdf(requestId, token, pdf);
            runOnUiThread(() -> {
                progress.setVisibility(View.GONE);
                if (!result.success) {
                    String message = "Could not download PDF";
                    try {
                        message = new JSONObject(result.body).optString("error", message);
                    } catch (Exception ignored) {
                        if (!result.body.isEmpty()) message = result.body;
                    }
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                    return;
                }
                Uri uri = FileProvider.getUriForFile(this,
                        getPackageName() + ".fileprovider", pdf);
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(uri, "application/pdf");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    startActivity(intent);
                } catch (android.content.ActivityNotFoundException error) {
                    Toast.makeText(this, "Install a PDF viewer to open this file",
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void showEditDialog(JSONObject job) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        form.setPadding(padding, padding / 2, padding, 0);

        EditText title = new EditText(this);
        title.setHint("Document title");
        title.setText(job.optString("document_title"));
        EditText pages = new EditText(this);
        pages.setHint("Page count");
        pages.setInputType(InputType.TYPE_CLASS_NUMBER);
        pages.setText(String.valueOf(job.optInt("page_count")));
        EditText copies = new EditText(this);
        copies.setHint("Copies");
        copies.setInputType(InputType.TYPE_CLASS_NUMBER);
        copies.setText(String.valueOf(job.optInt("copies")));
        Spinner mode = new Spinner(this);
        mode.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Black and white", "Colour"}));
        mode.setSelection("colour".equals(job.optString("print_mode")) ? 1 : 0);
        form.addView(title);
        form.addView(pages);
        form.addView(copies);
        form.addView(mode);

        new AlertDialog.Builder(this)
                .setTitle("Edit pending job")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    try {
                        String updatedTitle = title.getText().toString().trim();
                        int pageCount = Integer.parseInt(pages.getText().toString());
                        int copyCount = Integer.parseInt(copies.getText().toString());
                        if (updatedTitle.isEmpty() || pageCount < 1 || copyCount < 1) {
                            Toast.makeText(this, "Enter a title and positive page/copy counts",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        editJob(job.optInt("request_id"),
                                updatedTitle,
                                pageCount,
                                copyCount,
                                mode.getSelectedItemPosition() == 0
                                        ? "black_and_white" : "colour");
                    } catch (NumberFormatException ignored) {
                        Toast.makeText(this, "Pages and copies must be numbers",
                                Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private void editJob(int id, String title, int pages, int copies, String mode) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("request_id", id);
                body.put("edit", true);
                body.put("document_title", title);
                body.put("page_count", pages);
                body.put("copies", copies);
                body.put("print_mode", mode);
                ApiClient.ApiResult result = ApiClient.putJson("requests.php", body, token);
                runOnUiThread(() -> {
                    Toast.makeText(this,
                            result.success ? "Job updated"
                                    : responseMessage(result.body, "Could not update job"),
                            Toast.LENGTH_LONG).show();
                    if (result.success) loadJobs();
                });
            } catch (Exception error) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Could not prepare job update", Toast.LENGTH_LONG).show());
            }
        });
    }

    private void confirmCancel(int id) {
        new AlertDialog.Builder(this)
                .setTitle("Cancel print job")
                .setMessage("This cannot be undone.")
                .setNegativeButton("Keep", null)
                .setPositiveButton("Cancel job", (dialog, which) -> {
                    Executors.newSingleThreadExecutor().execute(() -> {
                        try {
                            JSONObject body = new JSONObject();
                            body.put("request_id", id);
                            body.put("cancel", true);
                            ApiClient.ApiResult result = ApiClient.putJson("requests.php", body, token);
                            runOnUiThread(() -> {
                                Toast.makeText(this,
                                        result.success ? "Job cancelled"
                                                : responseMessage(result.body, "Could not cancel job"),
                                        Toast.LENGTH_LONG).show();
                                if (result.success) loadJobs();
                            });
                        } catch (Exception error) {
                            runOnUiThread(() -> Toast.makeText(this,
                                    "Could not prepare cancellation", Toast.LENGTH_LONG).show());
                        }
                    });
                })
                .show();
    }

    private void updateStatus(int id, String status) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("request_id", id);
                body.put("status", status);
                ApiClient.ApiResult result = ApiClient.putJson("requests.php", body, token);
                runOnUiThread(() -> {
                    Toast.makeText(this,
                            result.success ? "Status updated"
                                    : responseMessage(result.body, "Status update rejected"),
                            Toast.LENGTH_LONG).show();
                    if (result.success) loadJobs();
                });
            } catch (Exception error) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Could not prepare status update", Toast.LENGTH_LONG).show());
            }
        });
    }

    private String responseMessage(String body, String fallback) {
        try {
            return new JSONObject(body).optString("error", fallback);
        } catch (Exception ignored) {
            return body == null || body.trim().isEmpty() ? fallback : body;
        }
    }
}
