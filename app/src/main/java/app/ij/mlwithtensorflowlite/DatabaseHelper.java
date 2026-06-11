package app.ij.mlwithtensorflowlite;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.content.ContentValues;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "farmer.db";
    private static final int DATABASE_VERSION = 1;

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS user_details (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "state TEXT, " +
                "district TEXT, " +
                "block TEXT, " +
                "variety TEXT, " +
                "mobile TEXT, " +
                "crop_cycle TEXT, " +
                "latitude REAL, " +
                "longitude REAL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Drop and recreate the table if upgrading (adjust as needed)
        db.execSQL("DROP TABLE IF EXISTS user_details");
        onCreate(db);
    }

    public boolean insertUserDetails(String state, String district, String block, String variety, String mobile, String cropCycle, double latitude, double longitude) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("state", state);
        values.put("district", district);
        values.put("block", block);
        values.put("variety", variety);
        values.put("mobile", mobile);
        values.put("crop_cycle", cropCycle);
        values.put("latitude", latitude);
        values.put("longitude", longitude);
        long result = db.insert("user_details", null, values);
        return result != -1;
    }
}
