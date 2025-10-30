package com.example.task_16;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

public class DashboardActivity extends AppCompatActivity {

    CardView plankPoseCard, cobraPoseCard, doubleLegRaiseCard;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        plankPoseCard = findViewById(R.id.card_plank_pose);
        cobraPoseCard = findViewById(R.id.card_cobra_pose);
        doubleLegRaiseCard = findViewById(R.id.card_double_leg_raise);

        plankPoseCard.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, PlankActivity.class);
            startActivity(intent);
        });

        cobraPoseCard.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, CobraActivity.class);
            startActivity(intent);
        });

        doubleLegRaiseCard.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, DoubleLegRaiseActivity.class);
            startActivity(intent);
        });
    }
}
