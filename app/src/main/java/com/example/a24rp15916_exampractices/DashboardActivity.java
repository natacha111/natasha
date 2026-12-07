package com.example.a24rp15916_exampractices;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.util.concurrent.Executors;

public class DashboardActivity extends AppCompatActivity {
    private String token;
    private String role;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        SharedPreferences preferences = getSharedPreferences("print_app", MODE_PRIVATE);
        token = preferences.getString("token", "");
        role = preferences.getString("role", "");
        String name = preferences.getString("name", "User");

        TextView welcome = findViewById(R.id.welcomeText);
        Button primary = findViewById(R.id.primaryButton);
        Button secondary = findViewById(R.id.secondaryButton);
        Button historyButton = findViewById(R.id.historyButton);
        Button logout = findViewById(R.id.logoutButton);
        TextView roleLabel = findViewById(R.id.roleText);
        welcome.setText("Welcome, " + name);

        if ("staff_requester".equals(role)) {
            roleLabel.setText("STAFF REQUESTER");
            primary.setText("Submit print job");
            secondary.setText("View my jobs");
            primary.setOnClickListener(view ->
                    startActivity(new Intent(this, SubmitActivity.class)));
            secondary.setOnClickListener(view -> {
                Intent intent = new Intent(this, JobsActivity.class);
                intent.putExtra("history", false);
                startActivity(intent);
            });
            historyButton.setVisibility(View.VISIBLE);
            historyButton.setOnClickListener(view -> {
                Intent intent = new Intent(this, JobsActivity.class);
                intent.putExtra("history", true);
                startActivity(intent);
            });
        } else {
            roleLabel.setText("PRINT OPERATOR");
            primary.setText("View active jobs");
            secondary.setText("View job history");
            primary.setOnClickListener(view -> {
                Intent intent = new Intent(this, JobsActivity.class);
                intent.putExtra("history", false);
                startActivity(intent);
            });
            secondary.setOnClickListener(view -> {
                Intent intent = new Intent(this, JobsActivity.class);
                intent.putExtra("history", true);
                startActivity(intent);
            });

            Button register = new Button(this);
            register.setText("Register staff requester");
            register.setOnClickListener(view -> showRegistrationDialog());
            ((LinearLayout) findViewById(R.id.operatorActions)).addView(register);
        }

        logout.setOnClickListener(view -> {
            preferences.edit().clear().apply();
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }

    private void showRegistrationDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        form.setPadding(padding, padding / 2, padding, 0);

        EditText name = new EditText(this);
        name.setHint("Full name");
        EditText username = new EditText(this);
        username.setHint("Username");
        EditText password = new EditText(this);
        password.setHint("Password (minimum 8 characters)");
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(name);
        form.addView(username);
        form.addView(password);

        new AlertDialog.Builder(this)
                .setTitle("Register staff requester")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Register", (dialog, which) -> {
                    register(name.getText().toString(), username.getText().toString(),
                            password.getText().toString());
                })
                .show();
    }

    private void register(String name, String username, String password) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("full_name", name);
                body.put("username", username);
                body.put("password", password);
                ApiClient.ApiResult result = ApiClient.postJson("register.php", body, token);
                runOnUiThread(() -> {
                    try {
                        JSONObject response = new JSONObject(result.body);
                        Toast.makeText(this,
                                result.success ? response.optString("message")
                                        : response.optString("error", "Registration failed"),
                                Toast.LENGTH_LONG).show();
                    } catch (Exception ignored) {
                        Toast.makeText(this, "Registration failed", Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception ignored) {
                runOnUiThread(() ->
                        Toast.makeText(this, "Could not prepare registration", Toast.LENGTH_LONG).show());
            }
        });
    }
}
