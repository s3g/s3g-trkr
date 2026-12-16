package com.s3g.trkr;

import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** ROUT's Scenes library, using TRKR's scene storage and recall. */
final class SceneLibraryPanel {
    private final TrkrActivity owner;
    SceneLibraryPanel(TrkrActivity owner) { this.owner = owner; }

    private static final class Entry {
        final File file;
        final String name;
        Entry(File file, String name) { this.file = file; this.name = name; }
        @Override public String toString() { return name; }
    }

    private DeckDialog.Builder menu() { return owner.dialog().sceneStyle(); }
    private int dp(int value) { return DeckStyle.dp(owner, value); }

    private Button action(LinearLayout parent, String label, Runnable run) {
        Button button = new Button(owner);
        DeckStyle.sceneButton(button, false);
        button.setText(label);
        button.setOnClickListener(view -> run.run());
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(0, dp(42), 1);
        if (parent.getChildCount() != 0) place.leftMargin = dp(5);
        place.topMargin = place.bottomMargin = dp(2);
        parent.addView(button, place);
        return button;
    }

    void show(File[] filesInLibrary) {
        List<Entry> entries = new ArrayList<>();
        for (File file : filesInLibrary) entries.add(new Entry(file, owner.banks.sceneName(file)));
        LinearLayout body = new LinearLayout(owner);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(8), 0, 0);
        Set<File> checked = new LinkedHashSet<>();
        DeckDialog.Builder builder = menu().setTitle("Scenes").setView(body).setNegativeButton("Close", null);
        if (!entries.isEmpty()) builder.setPositiveButton("Delete", null);
        File current = owner.openScene;
        if (current != null) builder.setNeutralButton("Manage", (view, which) ->
                owner.manageScene(current, true));
        DeckDialog dialog = builder.create();

        LinearLayout actions = new LinearLayout(owner);
        action(actions, current == null ? "Save" : "Save as", () -> {
            dialog.dismiss();
            owner.saveBankScene(true);
        });

        Button update = action(actions, "Update", () -> {
            dialog.dismiss();
            owner.updateBankScene(true);
        });

        update.setEnabled(current != null);
        action(actions, "Project", () -> {
            dialog.dismiss();
            showProject();
        });

        body.addView(actions, new LinearLayout.LayoutParams(-1, -2));

        if (entries.isEmpty()) {
            TextView empty = DeckStyle.label(owner);
            empty.setText("No saved scenes");
            empty.setTextColor(PanelView.DIM);
            empty.setGravity(Gravity.CENTER);
            body.addView(empty, new LinearLayout.LayoutParams(-1, dp(60)));
        } else {
            Button delete = dialog.getButton(DeckDialog.BUTTON_POSITIVE);
            delete.setEnabled(false);
            delete.setOnClickListener(view -> {
                owner.confirmSceneDeletion(new ArrayList<>(checked), dialog, true);
            });
            ListView list = new ListView(owner);
            DeckStyle.styleList(list);
            ArrayAdapter<Entry> adapter = new ArrayAdapter<Entry>(
                    owner, android.R.layout.simple_list_item_1, entries) {
                @Override public View getView(int position, View recycled, ViewGroup parent) {
                    LinearLayout row = (LinearLayout) recycled;
                    if (row == null) {
                        row = new LinearLayout(owner);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        CheckBox box = new CheckBox(owner);
                        DeckStyle.menuToggle(box);
                        box.setFocusable(false);
                        row.addView(box, new LinearLayout.LayoutParams(dp(48), dp(46)));
                        TextView title = new TextView(owner);
                        DeckStyle.menuRow(title);
                        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
                    }
                    Entry entry = getItem(position);
                    CheckBox box = (CheckBox) row.getChildAt(0);
                    box.setOnCheckedChangeListener(null);
                    box.setChecked(checked.contains(entry.file));
                    box.setContentDescription("Select " + entry.name + " for deletion");
                    box.setOnCheckedChangeListener((view, selected) -> {
                        if (selected) checked.add(entry.file);
                        else checked.remove(entry.file);
                        delete.setEnabled(!checked.isEmpty());
                        delete.setText(checked.isEmpty() ? "Delete" : "Delete " + checked.size());
                    });
                    TextView title = (TextView) row.getChildAt(1);
                    title.setText(entry.name);
                    boolean recalled = entry.file.equals(current);
                    title.setActivated(recalled);
                    title.setTextColor(recalled ? PanelView.HIT : PanelView.TEXT);
                    return row;
                }
            };
            list.setAdapter(adapter);
            list.setOnItemClickListener((parent, row, position, id) -> {
                Entry entry = adapter.getItem(position);
                dialog.dismiss();
                owner.selectScene(entry.file);
            });
            list.setOnItemLongClickListener((parent, row, position, id) -> {
                Entry entry = adapter.getItem(position);
                dialog.dismiss();
                owner.manageScene(entry.file, true);
                return true;
            });
            if (entries.size() > TrkrConsole.SCENES_PER_PAGE) {
                EditText search = DeckStyle.sceneInput(owner);
                search.setSingleLine();
                search.setHint("Find a scene");
                search.setInputType(InputType.TYPE_CLASS_TEXT);
                search.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
                    @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                        adapter.getFilter().filter(text);
                    }
                    @Override public void afterTextChanged(Editable text) { }
                });
                LinearLayout.LayoutParams field = new LinearLayout.LayoutParams(-1, -2);
                field.topMargin = dp(4);
                body.addView(search, field);
                body.setFocusableInTouchMode(true);
                body.requestFocus();
            }
            int maxHeight = Math.min(dp(235), owner.getResources().getDisplayMetrics().heightPixels / 2);
            LinearLayout.LayoutParams rows = new LinearLayout.LayoutParams(-1,
                    Math.min(maxHeight, entries.size() * dp(47)), 1);
            rows.topMargin = dp(5);
            body.addView(list, rows);
            // Keep the recalled scene visible when reopening a long list.
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).file.equals(current)) {
                    list.setSelection(i);
                    break;
                }
            }
        }
        dialog.show();
    }

    void nameItem(String title, String proposed, String field, int length, Runnable cancel,
                          java.util.function.Consumer<String> accept) {
        LinearLayout body = new LinearLayout(owner);
        body.setPadding(0, dp(8), 0, 0);
        EditText input = DeckStyle.sceneInput(owner);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(length)});
        input.setText(proposed);
        input.setSelectAllOnFocus(true);
        input.setHint(field);
        body.addView(input, new LinearLayout.LayoutParams(-1, -2));
        DeckDialog dialog = menu().setTitle(title).setView(body)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", (view, which) -> {
                    if (cancel != null) cancel.run();
                }).create();

        dialog.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty()) {
                input.setError("Enter a name");
                return;
            }
            dialog.dismiss();
            accept.accept(name);
        });
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            dialog.getButton(DeckDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        input.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
    }

    private static String beats(double beats) {
        return java.math.BigDecimal.valueOf(beats).setScale(2, java.math.RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString();
    }

    void showPhrase(File file, int[][] ticks, int auto, int setting, boolean reopen) {
        List<Integer> values = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        values.add(0);
        labels.add(auto > 0 ? "Auto  ·  " + beats(auto / (double)Pattern.PPQN) + " beats" : "Auto  ·  no playing lanes");
        for (int bank = 0; bank < ticks.length; ++bank) {
            for (int lane = 0; lane < ticks[bank].length; ++lane) {
                if (ticks[bank][lane] == 0) continue;
                values.add(-1 - bank * Pattern.GROUPS - lane);
                labels.add(TrkrBanks.letter(bank) + ":" + Pattern.PADS[lane] + "  ·  "
                    + beats(ticks[bank][lane] / (double)Pattern.PPQN) + " beats");
            }
        }
        int selected = setting > 0 ? values.size() : values.indexOf(setting);
        labels.add(setting > 0 ? "Set Beats  ·  " + beats(setting / 4.0) : "Set Beats");
        menu().setTitle("Phrase Length  /  " + owner.banks.sceneName(file))
            .setSingleChoiceItems(labels.toArray(new String[0]), selected, (dialog, which) -> {
                if (which < values.size()) owner.saveScenePhrase(file, values.get(which), reopen);
                else enterBeats(file, setting, reopen, () -> showPhrase(file, ticks, auto, setting, reopen));
            }).setNegativeButton("Back", (dialog, which) -> owner.manageScene(file, reopen)).show();
    }

    private void enterBeats(File file, int setting, boolean reopen, Runnable back) {
        EditText field = DeckStyle.sceneInput(owner);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setHint("0.25–128 beats");
        field.setContentDescription("Scene phrase beats");
        if (setting > 0) field.setText(beats(setting / 4.0));
        DeckDialog dialog = menu().setTitle("Phrase Beats  /  " + owner.banks.sceneName(file)).setView(field)
            .setNegativeButton("Back", (d, which) -> back.run()).setPositiveButton("Save", null).create();
        Button save = dialog.getButton(DeckDialog.BUTTON_POSITIVE);
        save.setOnClickListener(view -> {
            int quarters;
            try {
                quarters = new java.math.BigDecimal(field.getText().toString().trim())
                    .multiply(java.math.BigDecimal.valueOf(4)).intValueExact();
            } catch (NumberFormatException | ArithmeticException invalid) { quarters = 0; }
            if (quarters < 1 || quarters > 512) { field.setError("Enter 0.25–128 beats in quarter-beat steps"); return; }
            dialog.dismiss();
            owner.saveScenePhrase(file, quarters, reopen);
        });
        field.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            save.performClick();
            return true;
        });
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.requestFocus();
        field.selectAll();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
    }

    private void showProject() {
        menu().setTitle("TRKR project").setItems(new String[]{"Back up project", "Restore project", "TRKR folder"},
            (dialog, which) -> {
                if (which == 0) owner.song.saveProjectFile();
                else if (which == 1) owner.song.loadProjectFile();
                else owner.song.openTrkrFolder();
            }).setNegativeButton("Back", (dialog, which) -> owner.chooseBankScene()).show();
    }
}
