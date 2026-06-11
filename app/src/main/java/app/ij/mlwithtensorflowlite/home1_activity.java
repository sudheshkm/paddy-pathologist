// File: home1_activity.java
package app.ij.mlwithtensorflowlite;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

public class home1_activity extends AppCompatActivity {

    private static final String PREF_NAME = "FarmerPrefs";
    private static final String PREF_LANGUAGE_CODE = "language";
    private SharedPreferences sharedPreferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Initialize SharedPreferences
        sharedPreferences = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);

        // Apply the saved language before setting the layout
        setLocale(sharedPreferences.getString(PREF_LANGUAGE_CODE, "en"));

        setContentView(R.layout.activity_home1);

        // Initialize UI components
        Spinner spinnerLanguage = findViewById(R.id.spinnerLanguage);
        Button btnGetStarted = findViewById(R.id.btnGetStarted);

        // Define the languages to display in the spinner
        String[] languages = {"English", "മലയാളം", "தமிழ்", "हिंदी"};
        String[] languageCodes = {"en", "ml", "ta", "hi"};

        // Create an ArrayAdapter for the spinner
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, languages);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerLanguage.setAdapter(adapter);

        // Set the initial selection based on the saved language
        String currentLanguageCode = sharedPreferences.getString(PREF_LANGUAGE_CODE, "en");
        for (int i = 0; i < languageCodes.length; i++) {
            if (languageCodes[i].equals(currentLanguageCode)) {
                spinnerLanguage.setSelection(i);
                break;
            }
        }

        // Handle language selection
        spinnerLanguage.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parentView, android.view.View selectedItemView, int position, long id) {
                String selectedLanguageCode = languageCodes[position];
                String savedLanguageCode = sharedPreferences.getString(PREF_LANGUAGE_CODE, "en");

                // Only change if a new language is selected
                if (!selectedLanguageCode.equals(savedLanguageCode)) {
                    saveLanguage(selectedLanguageCode); // local only
                    recreate(); // Recreate activity to apply the new language
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parentView) {
                // Do nothing
            }
        });

        // Handle button clicks
        btnGetStarted.setOnClickListener(v -> {
            // Go to Registration screen (user info via spinners + text inputs)
            Intent intent = new Intent(home1_activity.this, RegistrationActivity.class);
            startActivity(intent);
        });
    }

    // Method to set the app's locale
    private void setLocale(String languageCode) {
        Locale locale = new Locale(languageCode);
        Locale.setDefault(locale);
        Resources resources = getResources();
        Configuration config = resources.getConfiguration();
        config.setLocale(locale);
        resources.updateConfiguration(config, resources.getDisplayMetrics());
    }

    // Save the selected language locally (SharedPreferences)
    private void saveLanguage(String languageCode) {
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putString(PREF_LANGUAGE_CODE, languageCode);
        editor.apply();
    }
}
