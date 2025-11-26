package com.apc.cng_hpcl.ui.driver;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.Response;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.apc.cng_hpcl.R;
import com.apc.cng_hpcl.home.newTrans.NewTransActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class DriverFragment extends Fragment {
    private static final String TAG = "DriverFragment";

    // LCV API (use the URL you gave)
    private static final String LCV_API_URL =
            "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser//API/lcv_api.php?apicall=readLCV";

    private Context mContext;
    private View root;
    private Spinner lcvSpinner;
    private Button submitButton;
    private List<String> lcvList;
    private NavController navController;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        mContext = context;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        // IMPORTANT: inflate the fragment layout (must match nav_graph / tools:layout)
        root = inflater.inflate(R.layout.activity_driver, container, false);
        return root;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Get NavController - use the view passed to this method
        try {
            navController = Navigation.findNavController(view);
        } catch (IllegalStateException e) {
            Log.e(TAG, "Could not find NavController: " + e.getMessage());
            Toast.makeText(mContext, "Navigation setup error", Toast.LENGTH_SHORT).show();
            return;
        }

        // Bind views
        lcvSpinner = view.findViewById(R.id.lcv_spinner);
        submitButton = view.findViewById(R.id.button_submit);

        if (lcvSpinner == null || submitButton == null) {
            Log.e(TAG, "Required views missing. Check layout file.");
            Toast.makeText(mContext, "UI error: missing views", Toast.LENGTH_LONG).show();
            return;
        }

        lcvList = new ArrayList<>();
        lcvList.add("Select LCV Number");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(mContext, android.R.layout.simple_spinner_item, lcvList);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        lcvSpinner.setAdapter(adapter);

        fetchLcvNumbers();

        submitButton.setOnClickListener(v -> {
            String selected = (String) lcvSpinner.getSelectedItem();
            if (selected == null || selected.isEmpty() || selected.equals("Select LCV Number")) {
                Toast.makeText(mContext, "Please select a valid LCV number", Toast.LENGTH_SHORT).show();
                return;
            }
            navigateToReadingFragment(selected);
        });
    }

    private void fetchLcvNumbers() {
        RequestQueue queue = Volley.newRequestQueue(mContext);
        StringRequest req = new StringRequest(Request.Method.GET, LCV_API_URL,
                new Response.Listener<String>() {
                    @Override
                    public void onResponse(String response) {
                        Log.d(TAG, "LCV API raw response: " + response);
                        try {
                            JSONObject rootObj = new JSONObject(response);

                            JSONArray dataArr = null;
                            if (rootObj.has("data")) {
                                dataArr = rootObj.optJSONArray("data");
                            } else if (rootObj.has("payload")) {
                                dataArr = rootObj.optJSONArray("payload");
                            }

                            lcvList.clear();
                            lcvList.add("Select LCV Number");

                            if (dataArr != null) {
                                for (int i = 0; i < dataArr.length(); i++) {
                                    JSONObject it = dataArr.optJSONObject(i);
                                    if (it == null) continue;
                                    String lcv = it.optString("Lcv_Num", "").trim();
                                    if (lcv.isEmpty()) {
                                        lcv = it.optString("LCV_Num", it.optString("lcv", ""));
                                    }
                                    if (!lcv.isEmpty()) lcvList.add(lcv);
                                }
                            } else {
                                Log.w(TAG, "No 'data' array in LCV response");
                            }

                            ArrayAdapter<String> adapter = new ArrayAdapter<>(mContext, android.R.layout.simple_spinner_item, lcvList);
                            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                            lcvSpinner.setAdapter(adapter);

                        } catch (JSONException e) {
                            Log.e(TAG, "JSON parse error: " + e.getMessage());
                            Toast.makeText(mContext, "Failed to parse LCV data", Toast.LENGTH_SHORT).show();
                        }
                    }
                },
                new Response.ErrorListener() {
                    @Override
                    public void onErrorResponse(VolleyError error) {
                        Log.e(TAG, "Volley error fetching LCVs: " + error.toString());
                        Toast.makeText(mContext, "Failed to fetch LCVs", Toast.LENGTH_LONG).show();
                    }
                });

        queue.add(req);
    }

    private void navigateToReadingFragment(String lcvNumber) {
        Log.d(TAG, "Navigating to reading screen for LCV: " + lcvNumber);

        // Create bundle with required data
        Bundle bundle = new Bundle();
        bundle.putString("username", lcvNumber);
        bundle.putString("lcv", lcvNumber);
        bundle.putString("transId", "TRANS_" + System.currentTimeMillis());
        bundle.putString("mgsId", "");
        bundle.putString("dbsId", "");
        bundle.putInt("stage", 0);

        // Navigate using NavController
        try {
            navController.navigate(R.id.action_driverFragment_to_readingFragment, bundle);
        } catch (Exception e) {
            Log.e(TAG, "Navigation error: " + e.getMessage());
            Toast.makeText(mContext, "Navigation error. Please check nav_graph.xml", Toast.LENGTH_LONG).show();
        }
    }

}