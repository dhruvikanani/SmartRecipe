package com.example.smartrecipe.activities;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.smartrecipe.R;
import com.example.smartrecipe.api.ApiResponse;
import com.example.smartrecipe.api.RetrofitClient;
import com.example.smartrecipe.models.AuthResponse;
import com.example.smartrecipe.utils.NetworkUtils;
import com.example.smartrecipe.utils.SessionManager;
import com.example.smartrecipe.utils.ValidationUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.HashMap;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText etEmail, etPassword;
    private MaterialButton btnLogin;
    private ProgressBar progressBar;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        sessionManager = new SessionManager(this);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);
        progressBar = findViewById(R.id.progressBar);

        btnLogin.setOnClickListener(v -> attemptLogin());
        findViewById(R.id.tvGoRegister).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
        findViewById(R.id.tvForgotPassword).setOnClickListener(v -> showForgotPasswordDialog());
    }

    private void attemptLogin() {
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

        if (!ValidationUtils.isValidEmail(email)) {
            etEmail.setError("Enter a valid email address");
            etEmail.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            etPassword.setError("Password is required");
            etPassword.requestFocus();
            return;
        }
        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, getString(R.string.no_internet), Toast.LENGTH_LONG).show();
            return;
        }

        setLoading(true);
        Map<String, String> body = new HashMap<>();
        body.put("email", email);
        body.put("password", password);

        RetrofitClient.getApiService(this).login(body).enqueue(new Callback<AuthResponse>() {
            @Override
            public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                setLoading(false);
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    AuthResponse auth = response.body();
                    if (auth.isRequires2FA()) {
                        String targetEmail = auth.getEmail() != null ? auth.getEmail() : email;
                        Toast.makeText(LoginActivity.this,
                                auth.getMessage() != null ? auth.getMessage() : "Confirmation code sent to your email.",
                                Toast.LENGTH_LONG).show();
                        showTwoFactorDialog(targetEmail);
                    } else {
                        completeLogin(auth);
                    }
                } else {
                    String msg = response.body() != null && response.body().getMessage() != null
                            ? response.body().getMessage()
                            : NetworkUtils.parseError(response);
                    Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(Call<AuthResponse> call, Throwable t) {
                setLoading(false);
                Toast.makeText(LoginActivity.this, "Server unavailable: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void completeLogin(AuthResponse auth) {
        sessionManager.saveSession(auth.getUser(), auth.getToken());
        Toast.makeText(LoginActivity.this, "Welcome, " + auth.getUser().getName(), Toast.LENGTH_SHORT).show();
        Intent intent = sessionManager.isAdmin()
                ? new Intent(LoginActivity.this, AdminDashboardActivity.class)
                : new Intent(LoginActivity.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void showTwoFactorDialog(String email) {
        EditText input = new EditText(this);
        input.setHint("Enter 6-digit confirmation code");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        input.setPadding(48, 32, 48, 24);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("2-Factor Authentication")
                .setMessage("Enter the 6-digit confirmation code sent to " + email)
                .setView(input)
                .setCancelable(false)
                .setPositiveButton("Verify", null)
                .setNeutralButton("Resend Code", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String otp = input.getText().toString().trim();
                if (otp.length() != 6) {
                    input.setError("Enter the 6-digit code");
                    input.requestFocus();
                    return;
                }
                verifyTwoFactorOtp(email, otp, dialog);
            });

            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> resendTwoFactorOtp(email));
        });

        dialog.show();
    }

    private void verifyTwoFactorOtp(String email, String otp, AlertDialog dialog) {
        setLoading(true);
        Map<String, String> body = new HashMap<>();
        body.put("email", email);
        body.put("otp", otp);

        RetrofitClient.getApiService(this).verify2FA(body).enqueue(new Callback<AuthResponse>() {
            @Override
            public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                setLoading(false);
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    dialog.dismiss();
                    completeLogin(response.body());
                } else {
                    String msg = response.body() != null && response.body().getMessage() != null
                            ? response.body().getMessage()
                            : NetworkUtils.parseError(response);
                    Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(Call<AuthResponse> call, Throwable t) {
                setLoading(false);
                Toast.makeText(LoginActivity.this, "Verification failed: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void resendTwoFactorOtp(String email) {
        setLoading(true);
        Map<String, String> body = new HashMap<>();
        body.put("email", email);

        RetrofitClient.getApiService(this).resend2FA(body).enqueue(new Callback<ApiResponse<Object>>() {
            @Override
            public void onResponse(Call<ApiResponse<Object>> call, Response<ApiResponse<Object>> response) {
                setLoading(false);
                String msg = response.body() != null && response.body().getMessage() != null
                        ? response.body().getMessage()
                        : NetworkUtils.parseError(response);
                Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
            }

            @Override
            public void onFailure(Call<ApiResponse<Object>> call, Throwable t) {
                setLoading(false);
                Toast.makeText(LoginActivity.this, "Failed to resend code: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showForgotPasswordDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 16);

        EditText etResetEmail = new EditText(this);
        etResetEmail.setHint("Registered Email");
        etResetEmail.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);

        EditText etResetPhone = new EditText(this);
        etResetPhone.setHint("Registered Phone Number");
        etResetPhone.setInputType(InputType.TYPE_CLASS_PHONE);

        EditText etNewPassword = new EditText(this);
        etNewPassword.setHint("New Password (min 6 chars)");
        etNewPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        layout.addView(etResetEmail);
        layout.addView(etResetPhone);
        layout.addView(etNewPassword);

        new AlertDialog.Builder(this)
                .setTitle("Reset Password")
                .setMessage("Verify your registered email and phone number to set a new password.")
                .setView(layout)
                .setPositiveButton("Reset Password", (dialog, which) -> {
                    String email = etResetEmail.getText().toString().trim();
                    String phone = etResetPhone.getText().toString().trim();
                    String newPass = etNewPassword.getText().toString();

                    if (!ValidationUtils.isValidEmail(email)) {
                        Toast.makeText(this, "Enter a valid email", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (phone.isEmpty()) {
                        Toast.makeText(this, "Enter your registered phone number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (newPass.length() < 6) {
                        Toast.makeText(this, "New password must be at least 6 characters", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    Map<String, String> body = new HashMap<>();
                    body.put("email", email);
                    body.put("phone", phone);
                    body.put("new_password", newPass);
                    RetrofitClient.getApiService(this).forgotPassword(body)
                            .enqueue(new Callback<ApiResponse<Object>>() {
                                @Override
                                public void onResponse(Call<ApiResponse<Object>> call, Response<ApiResponse<Object>> response) {
                                    String msg = (response.isSuccessful() && response.body() != null)
                                            ? response.body().getMessage()
                                            : NetworkUtils.parseError(response);
                                    Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
                                }

                                @Override
                                public void onFailure(Call<ApiResponse<Object>> call, Throwable t) {
                                    Toast.makeText(LoginActivity.this, "Failed: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!loading);
    }
}
