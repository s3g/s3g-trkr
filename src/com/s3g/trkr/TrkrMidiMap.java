package com.s3g.trkr;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Controller mappings are global to the app and address stable mixer or patch fields. */
final class TrkrMidiMap {
    private static final int LEVEL = 0, PAN = 1, SEND = 2, VOICE = 3, EFFECT = 4, ZONE = 5;
    private final TrkrActivity owner;
    private final Handler ui;
    private final SharedPreferences store;
    private final TrkrMidiInput input;
    private final Target[] targets = new Target[TrkrMidiInput.CC_KEYS];
    private final Runnable save = this::savePending;
    private int ports;
    private Target learning;
    private DeckDialog learnDialog;
    private Pattern pendingSave;
    private boolean changedMix, changedVoice;

    TrkrMidiMap(TrkrActivity owner, Handler ui) {
        this.owner = owner;
        this.ui = ui;
        store = owner.getSharedPreferences("midi-input-v1", Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> entry : store.getAll().entrySet()) {
            try {
                int cc = Integer.parseInt(entry.getKey());
                if (cc < 0 || cc >= targets.length || cc % 128 >= 120 || !(entry.getValue() instanceof String)) continue;
                Target target = Target.decode((String) entry.getValue());
                if (target != null && ccFor(target) < 0) targets[cc] = target;
            } catch (NumberFormatException ignored) { }
        }
        input = new TrkrMidiInput(owner, this::receive, this::applyBatch, count -> ports = count);
    }

    void start() { input.start(); }

    void stop() {
        if (learnDialog != null) learnDialog.dismiss();
        input.stop();
        savePending();
    }

    void open() {
        String status = ports < 0 ? "MIDI unavailable" : ports == 0 ? "Waiting for a MIDI controller"
            : ports + (ports == 1 ? " input port" : " input ports");
        String[] choices = {"Head A", "Head B", "Head X", "Head Y", "Mix effects", "XY FX", "Mappings"};
        owner.dialog().setTitle("MIDI input").setMessage(status).setItems(choices, (d, choice) -> {
            d.dismiss();
            ui.post(() -> {
                if (!owner.isVisible()) return;
                if (choice < Pattern.GROUPS) pickHead(choice);
                else if (choice == 4) pickEffect(false);
                else if (choice == 5) pickEffect(true);
                else showMappings();
            });
        }).setNegativeButton("Close", null).show();
    }

    void learnFocused() { arm(voice(owner.group, owner.focusedEnvelopeField())); }

    private Target voice(int head, int field) {
        int model = owner.pattern.group(head, 0);
        int synth = model < VoicePatch.SYNTHS && !baseField(field) ? owner.pattern.synth(head) : -1;
        return new Target(VOICE, head, model, synth, field);
    }

    private void pickHead(int head) {
        List<Target> fields = new ArrayList<>();
        fields.add(new Target(LEVEL, head, -1, -1, 0));
        fields.add(new Target(PAN, head, -1, -1, 0));
        for (int bus : MixEffects.SEND_ORDER) fields.add(new Target(SEND, head, -1, -1, bus));
        for (int page = 0; page < 2; ++page) {
            for (int field : VoicePatch.ENV_FIELDS[page]) fields.add(voice(head, field));
        }
        Pattern p = owner.pattern;
        for (int field : toneFields(p.group(head, 0), p.synth(head))) fields.add(voice(head, field));
        pick("MIDI learn · " + Pattern.PADS[head], fields);
    }

    private void pickEffect(boolean xy) {
        List<Target> fields = new ArrayList<>();
        if (xy) {
            fields.add(new Target(EFFECT, -1, -1, -1, MixEffects.XY_RETURN));
            for (int field = 0; field < FxZones.PARAMS.length; ++field) fields.add(new Target(ZONE, -1, -1, -1, field));
        } else {
            for (int[] page : MixEffects.CONTROLS)
                for (int field : page) fields.add(new Target(EFFECT, -1, -1, -1, field));
        }
        pick(xy ? "MIDI learn · XY FX" : "MIDI learn · effects", fields);
    }

    private void pick(String title, List<Target> fields) {
        String[] labels = new String[fields.size()];
        for (int i = 0; i < labels.length; ++i) labels[i] = mappingLabel(fields.get(i));
        owner.dialog().setTitle(title).setItems(labels, (d, choice) -> {
            d.dismiss();
            ui.post(() -> { if (owner.isVisible()) arm(fields.get(choice)); });
        })
            .setNegativeButton("Cancel", null).show();
    }

    private void arm(Target target) {
        if (learnDialog != null) learnDialog.dismiss();
        learning = target;
        DeckDialog prompt = owner.dialog().setTitle("Learn · " + target.label())
            .setMessage("Move the MIDI knob or fader to assign it.")
            .setNegativeButton("Cancel", null).create();
        learnDialog = prompt;
        prompt.setOnDismissListener(d -> {
            if (learnDialog == prompt) { learnDialog = null; learning = null; }
        });
        prompt.show();
    }

    private void showMappings() {
        List<Target> fields = new ArrayList<>();
        for (Target target : targets) if (target != null) fields.add(target);
        if (fields.isEmpty()) {
            owner.dialog().setTitle("MIDI mappings").setMessage("Choose a target in MIDI Input to learn its first mapping.")
                .setPositiveButton("Done", null).show();
            return;
        }
        String[] labels = new String[fields.size()];
        for (int i = 0; i < labels.length; ++i) labels[i] = mappingLabel(fields.get(i));
        owner.dialog().setTitle("MIDI mappings").setItems(labels, (d, which) -> {
            Target target = fields.get(which);
            owner.dialog().setTitle(mappingLabel(target)).setPositiveButton("Relearn", (w, i) -> arm(target))
                .setNeutralButton("Clear", (w, i) -> {
                    int old = ccFor(target);
                    if (old >= 0) { targets[old] = null; store.edit().remove(Integer.toString(old)).apply(); }
                }).setNegativeButton("Close", null).show();
        }).setNegativeButton("Close", null).show();
    }

    private String mappingLabel(Target target) {
        int cc = ccFor(target);
        return target.label() + (cc >= 0 ? " · " + describe(cc) : "");
    }

    private static String describe(int cc) { return "CH " + (1 + cc / 128) + " CC " + (cc % 128); }

    private int ccFor(Target target) {
        for (int cc = 0; cc < targets.length; ++cc)
            if (targets[cc] != null && targets[cc].id.equals(target.id)) return cc;
        return -1;
    }

    private void receive(int cc, int value) {
        if (learning != null) {
            Target target = learning;
            learning = null;
            int old = ccFor(target);
            SharedPreferences.Editor edit = store.edit();
            if (old >= 0) { targets[old] = null; edit.remove(Integer.toString(old)); }
            targets[cc] = target;
            edit.putString(Integer.toString(cc), target.id).apply();
            if (learnDialog != null) learnDialog.dismiss();
            owner.toast(target.label() + " · " + describe(cc));
            return;
        }
        Target target = targets[cc];
        if (target == null || owner.song.active()) return;
        Pattern p = owner.pattern;
        if (target.apply(p, value)) {
            if (target.kind == VOICE) changedVoice = true;
            else changedMix = true;
        }
    }

    private void applyBatch() {
        if (!changedMix && !changedVoice) return;
        if (changedVoice) owner.audio.change(owner.pattern);
        else owner.mixChanged();
        changedVoice = changedMix = false;
        pendingSave = owner.pattern;
        ui.removeCallbacks(save);
        ui.postDelayed(save, 250);
        owner.invalidateControls();
    }

    private void savePending() {
        ui.removeCallbacks(save);
        if (pendingSave == owner.pattern) owner.saveWorkspace();
        pendingSave = null;
    }

    private static boolean baseField(int field) {
        for (int page = 0; page < 2; ++page)
            for (int candidate : VoicePatch.ENV_FIELDS[page]) if (field == candidate) return true;
        return false;
    }

    private static int[] toneFields(int model, int synth) {
        int[] sample = VoicePatch.expandedSampleFields(model);
        if (sample != null) return sample;
        TonePages tone = VoicePatch.enginePages(model, synth);
        if (tone != null) return tone.fields;
        if (model >= Pattern.CUT_MODEL && model < VoicePatch.FULL_NOISE_MODEL) return VoicePatch.phraseFields(model);
        if (model < VoicePatch.SYNTHS && synth >= 0 && synth < VoicePatch.HIT_LABELS.length) return VoicePatch.ENV_FIELDS[2 + synth];
        return new int[0];
    }

    static final class Target {
        final int kind, head, model, synth, field;
        final String id;

        Target(int kind, int head, int model, int synth, int field) {
            this.kind = kind;
            this.head = head;
            this.model = model;
            this.synth = synth;
            this.field = field;
            id = kind + ":" + head + ":" + model + ":" + synth + ":" + field;
        }

        static Target decode(String id) {
            String[] parts = id.split(":");
            if (parts.length != 5) return null;
            Target target = new Target(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                Integer.parseInt(parts[3]), Integer.parseInt(parts[4]));
            return target.valid() ? target : null;
        }

        private boolean valid() {
            if (kind == EFFECT) return field >= 0 && field < MixEffects.LABELS.length;
            if (kind == ZONE) return field >= 0 && field < FxZones.PARAMS.length;
            if (head < 0 || head >= Pattern.GROUPS) return false;
            if (kind == LEVEL || kind == PAN) return true;
            if (kind == SEND) return field >= 0 && field <= MixEffects.XY;
            if (kind != VOICE || model < 0 || model >= VoicePatch.ENGINES || synth < -1 || synth >= VoicePatch.SYNTH_NAMES.length)
                return false;
            if (baseField(field)) return synth == -1;
            if ((model < VoicePatch.SYNTHS && synth < 0) || (model >= VoicePatch.SYNTHS && synth != -1)) return false;
            for (int candidate : toneFields(model, synth)) if (candidate == field) return true;
            return false;
        }

        private static String sendName(int bus) { return bus == MixEffects.XY ? "XY FX" : MixEffects.NAMES[bus]; }

        String label() {
            if (kind == EFFECT) {
                if (field == MixEffects.XY_RETURN) return "XY FX · Return";
                for (int page = 0; page < MixEffects.CONTROLS.length; ++page)
                    for (int candidate : MixEffects.CONTROLS[page])
                        if (candidate == field) return MixEffects.NAMES[page] + " · " + MixEffects.LABELS[field];
            }
            if (kind == ZONE) {
                int zone = 1;
                while (field >= FxZones.FIRST_PARAM[zone + 1]) ++zone;
                return FxZones.NAMES[zone] + " · " + FxZones.PARAMS[field].label;
            }
            String prefix = Pattern.PADS[head] + " · ";
            if (kind == LEVEL) return prefix + "Level";
            if (kind == PAN) return prefix + "Pan";
            if (kind == SEND) return prefix + sendName(field) + " send";
            if (baseField(field)) return prefix + (field == VoicePatch.PEAK_CUTOFF ? "Peak cutoff" : VoicePatch.LABELS[field]);
            TonePages tone = VoicePatch.enginePages(model, synth);
            String voice = synth >= 0 ? VoicePatch.SYNTH_NAMES[synth] : Pattern.MODELS[model];
            if (tone != null) return prefix + voice + " · " + VoicePatch.enginePageLabel(tone, model, field);
            int[] fields = toneFields(model, synth);
            for (int i = 0; i < fields.length; ++i) if (fields[i] == field)
                return prefix + voice + " · " + (synth >= 0 ? VoicePatch.HIT_LABELS[synth][i]
                    : VoicePatch.PHRASE_LABELS[model - Pattern.CUT_MODEL][i]);
            return prefix + voice + " · " + VoicePatch.lockLabel(field);
        }

        boolean apply(Pattern p, int ccValue) {
            float t = ccValue / 127f;
            int value;
            switch (kind) {
                case LEVEL: value = Math.round(t * 100);
                    if (value == p.level(head)) return false;
                    p.setGroup(head, 1, value);
                    break;
                case PAN: value = Math.round(t * 200) - 100;
                    if (ccValue == 64) value = 0;
                    if (value == p.pan(head)) return false;
                    p.setPan(head, value);
                    break;
                case SEND: value = Math.round(t * 100);
                    if (value == p.send(head, field)) return false;
                    p.setSend(head, field, value);
                    break;
                case EFFECT: value = MixEffects.sliderValue(field, t);
                    if (value == p.effect(field)) return false;
                    p.setEffect(field, value);
                    break;
                case ZONE: value = FxZones.PARAMS[field].sliderValue(t);
                    if (value == p.fxZoneParam(field)) return false;
                    p.setFxZoneParam(field, value);
                    break;
                case VOICE:
                    if (p.group(head, 0) != model || (synth >= 0 && p.synth(head) != synth)) return false;
                    value = VoicePatch.sliderValue(field, t);
                    if (value == p.voice(head, model, field)) return false;
                    p.editVoice(head, model, field, value);
                    break;
                default: return false;
            }
            return true;
        }
    }
}
