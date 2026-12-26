package com.your_game_library;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Bottom sheet for a game the user stopped playing: paused or dropped, when and why. */
final class StoppedSheet {

    interface OnSave {
        void onSave(String outcome, String date, @Nullable String reason, @Nullable Float hours);
    }

    private StoppedSheet() {
    }

    /**
     * @param current  game used to prefill the form, null for a new one
     * @param onCancel called when the sheet is closed without saving, may be null
     */
    static BottomSheetDialog show(Activity activity, @Nullable Game current, OnSave onSave, @Nullable Runnable onCancel) {
        BottomSheetDialog sheet = new BottomSheetDialog(activity, R.style.BottomSheetDialogTheme);
        View view = activity.getLayoutInflater().inflate(R.layout.layout_stopped_sheet, null);
        ChipGroup outcome = view.findViewById(R.id.cgStopOutcome);
        ChipGroup reasons = view.findViewById(R.id.cgStopReason);
        EditText etDate = view.findViewById(R.id.etStopDate);
        EditText etHours = view.findViewById(R.id.etStopHours);

        SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        etDate.setText(format.format(new Date()));
        if (current != null) {
            outcome.check(current.isDropped() ? R.id.chipDropped : R.id.chipPaused);
            if (current.getDateStopped() != null) etDate.setText(current.getDateStopped());
            if (current.getHoursPlayed() > 0) {
                etHours.setText(String.format(Locale.ROOT, "%.1f", current.getHoursPlayed()));
            }
            for (int i = 0; i < reasons.getChildCount(); i++) {
                Chip chip = (Chip) reasons.getChildAt(i);
                if (chip.getText().toString().equals(current.getStopReason())) reasons.check(chip.getId());
            }
        }

        etDate.setFocusable(false);
        etDate.setOnClickListener(v -> {
            Calendar day = Calendar.getInstance();
            try {
                day.setTime(format.parse(etDate.getText().toString()));
            } catch (ParseException ignored) {
                // Unreadable date: the picker opens on today.
            }
            DatePickerDialog picker = new DatePickerDialog(activity, R.style.MyDialogTheme, (p, y, m, d) -> {
                day.set(y, m, d);
                etDate.setText(format.format(day.getTime()));
            }, day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });

        sheet.setOnCancelListener(d -> {
            if (onCancel != null) onCancel.run();
        });
        view.findViewById(R.id.btnSaveStoppedGame).setOnClickListener(v -> {
            Float hours = null;
            String typed = etHours.getText().toString().trim().replace(',', '.');
            if (!typed.isEmpty()) {
                try {
                    hours = Float.parseFloat(typed);
                } catch (NumberFormatException e) {
                    etHours.setError(activity.getString(R.string.stopped_hours_invalid));
                    return;
                }
            }
            Chip reason = view.findViewById(reasons.getCheckedChipId());
            sheet.dismiss();
            onSave.onSave(
                    outcome.getCheckedChipId() == R.id.chipDropped ? Game.OUTCOME_DROPPED : Game.OUTCOME_PAUSED,
                    etDate.getText().toString(),
                    reason == null ? null : reason.getText().toString(),
                    hours);
        });

        sheet.setContentView(view);
        sheet.show();
        return sheet;
    }
}
