package com.example.a24rp15916_exampractices;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        String token = getSharedPreferences("print_app", MODE_PRIVATE).getString("token", "");
        if (!token.isEmpty()) openDashboard();

        EditText username = findViewById(R.id.username);
        EditText password = findViewById(R.id.password);
        Button login = findViewById(R.id.loginButton);
        Button createAccount = findViewById(R.id.createAccountButton);
        Button requesterDemo = findViewById(R.id.requesterDemoButton);
        Button operatorDemo = findViewById(R.id.operatorDemoButton);
        ProgressBar progress = findViewById(R.id.loginProgress);

        createAccount.setOnClickListener(view -> showCreateAccountDialog());
        requesterDemo.setOnClickListener(view -> {
            username.setText("staff1");
            password.setText("Password123!");
        });
        operatorDemo.setOnClickListener(view -> {
            username.setText("operator1");
            password.setText("Password123!");
        });

        login.setOnClickListener(view -> {
            String user = username.getText().toString().trim();
            String pass = password.getText().toString();
            if (user.isEmpty() || pass.isEmpty()) {
                Toast.makeText(this, "Enter both username and password", Toast.LENGTH_SHORT).show();
                return;
            }
            login.setEnabled(false);
            progress.setVisibility(View.VISIBLE);
            Executors.newSingleThreadExecutor().execute(() -> {
                try {
                    JSONObject body = new JSONObject();
                    body.put("username", user);
                    body.put("password", pass);
                    ApiClient.ApiResult result = ApiClient.postJson("login.php", body, null);
                    runOnUiThread(() -> {
                        login.setEnabled(true);
                        progress.setVisibility(View.GONE);
                        if (!result.success) {
                            showError(result.body);
                            return;
                        }
                        try {
                            JSONObject response = new JSONObject(result.body);
                            JSONObject account = response.getJSONObject("user");
                            getSharedPreferences("print_app", MODE_PRIVATE).edit()
                                    .putString("token", response.getString("token"))
                                    .putString("role", account.getString("role"))
                                    .putString("name", account.getString("full_name"))
                                    .apply();
                            openDashboard();
                        } catch (Exception error) {
                            showError("{\"error\":\"Invalid server response\"}");
                        }
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        login.setEnabled(true);
                        progress.setVisibility(View.GONE);
                        showError("{\"error\":\"Could not prepare login\"}");
                    });
                }
            });
        });
    }

    private void openDashboard() {
        startActivity(new Intent(this, DashboardActivity.class));
        finish();
    }

    private void showCreateAccountDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        form.setPadding(padding, padding / 2, padding, 0);

        EditText fullName = new EditText(this);
        fullName.setHint("Full name");
        EditText username = new EditText(this);
        username.setHint("Username");
        EditText password = new EditText(this);
        password.setHint("Password (minimum 8 characters)");
        password.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        form.addView(fullName);
        form.addView(username);
        form.addView(password);

        new AlertDialog.Builder(this)
                .setTitle("Create staff account")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (dialog, which) -> createAccount(
                        fullName.getText().toString(),
                        username.getText().toString(),
                        password.getText().toString()))
                .show();
    }

    private void createAccount(String fullName, String username, String password) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("full_name", fullName);
                body.put("username", username);
                body.put("password", password);
                ApiClient.ApiResult result = ApiClient.postJson("register.php", body, null);

                runOnUiThread(() -> {
                    if (!result.success) {
                        showError(result.body);
                        return;
                    }
                    EditText usernameField = findViewById(R.id.username);
                    EditText passwordField = findViewById(R.id.password);
                    usernameField.setText(username);
                    passwordField.setText(password);
                    new AlertDialog.Builder(this)
                            .setTitle("Account created")
                            .setMessage("Your account was created. You can now sign in.")
                            .setPositiveButton("OK", null)
                            .show();
                });
            } catch (Exception error) {
                runOnUiThread(() ->
                        Toast.makeText(this, "Could not create account", Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showError(String json) {
        String message = json == null || json.trim().isEmpty() ? "Login failed" : json.trim();
        try {
            JSONObject response = new JSONObject(json);
            message = response.optString("error",
                    response.optString("message", message));
            String detail = response.optString("detail", "");
            if (!detail.isEmpty()) message += "\n" + detail;
        } catch (Exception ignored) {}
        new AlertDialog.Builder(this)
                .setTitle("Sign in")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }
}