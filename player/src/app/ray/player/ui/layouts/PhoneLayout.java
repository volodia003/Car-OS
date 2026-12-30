package app.ray.player.ui.layouts;

import app.ray.player.bridge.GocBridge;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;
import app.ray.player.ui.layouts.BaseSubLayout;

import app.ray.player.ui.components.PanelDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Clean native Bluetooth device manager + Phonebook page for Volodia OS.
 * Talks directly to com.bt.bc03.BTService via GocBridge (no stock BT UI needed).
 */
public final class PhoneLayout extends BaseSubLayout {
    public static final class BtItem {
        public final String name;
        public final String address;
        public final boolean paired;
        public final int pairIndex;

        public BtItem(String name, String address, boolean paired, int pairIndex) {
            this.name = name;
            this.address = address;
            this.paired = paired;
            this.pairIndex = pairIndex;
        }
    }

    public static final class ContactItem {
        public final String name;
        public final String number;

        public ContactItem(String name, String number) {
            this.name = name;
            this.number = number;
        }
    }

    private final GocBridge goc;

    private final TextView localInfoView;
    private String currentLocalName = "Ford_Focus";
    private String currentPinCode = "0000";
    private final TextView tabDevicesBtn, tabContactsBtn;
    private final LinearLayout devicesPanel, contactsPanel;
    private final TextView discBtn, syncBtn, scanBtn, statusView, contactsStatusView;
    private final LinearLayout devicesList;
    private final EditText searchInput;

    private boolean scanning;
    private int activeSubTab; // 0=devices, 1=contacts
    private final Map<String, BtItem> devicesMap = new HashMap<String, BtItem>();
    private final List<ContactItem> contacts = new ArrayList<ContactItem>();

    public PhoneLayout(Context context, GocBridge goc, Theme theme, Runnable onClose) {
        super(context, theme, "Bluetooth", onClose);
        this.goc = goc;

        localInfoView = app.ray.player.core.UiFactory.makeChip(context, "Имя и PIN", Theme.BG_BTN, Theme.TEXT_MAIN);
        localInfoView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        localInfoView.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) { showBtIdentityDialog(); }
        });
        addHeaderRight(localInfoView, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(48)));

        // Sub-tab segmented row
        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(HORIZONTAL);
        tabDevicesBtn = makeBtn("Устройства", theme.accent, theme.accentText, 14);
        tabDevicesBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) { selectSubTab(0); }
        });
        LayoutParams t1 = new LayoutParams(0, dp(ThemeTokens.BTN_H), 1f);
        t1.rightMargin = dp(ThemeTokens.GAP_SM);
        tabs.addView(tabDevicesBtn, t1);

        tabContactsBtn = makeBtn("Контакты", Theme.BG_BTN, Theme.TEXT_MAIN, ThemeTokens.SP_CHIP);
        tabContactsBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) { selectSubTab(1); }
        });
        tabs.addView(tabContactsBtn, new LayoutParams(0, dp(ThemeTokens.BTN_H), 1f));
        LayoutParams tbLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tbLp.bottomMargin = dp(12);
        addView(tabs, tbLp);

        // --- DEVICES PANEL ---
        devicesPanel = new LinearLayout(context);
        devicesPanel.setOrientation(VERTICAL);

        LinearLayout devActions = new LinearLayout(context);
        devActions.setOrientation(HORIZONTAL);
        scanBtn = makeBtn("Поиск", theme.accent, theme.accentText, 14);
        scanBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                removeCallbacks(emptyTimeout);
                if (scanning) {
                    scanning = false;
                    PhoneLayout.this.goc.stopSearch();
                    statusView.setText("Поиск остановлен");
                } else {
                    scanning = true;
                    PhoneLayout.this.goc.startSearch();
                    statusView.setText("Идёт поиск устройств...");
                }
                updateScanBtn();
            }
        });
        LayoutParams a1 = new LayoutParams(0, dp(48), 1f);
        a1.rightMargin = dp(8);
        devActions.addView(scanBtn, a1);

        TextView refreshBtn = makeBtn("Обновить", Theme.BG_BTN, Theme.TEXT_MAIN, 14);
        refreshBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) { refreshDevices(); }
        });
        LayoutParams a2 = new LayoutParams(0, dp(48), 1f);
        a2.rightMargin = dp(8);
        devActions.addView(refreshBtn, a2);

        discBtn = makeBtn("Отключить", Theme.BG_BTN, 0xFFFF8A8D, 14);
        discBtn.setVisibility(GONE);
        discBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                PhoneLayout.this.goc.disconnectDevice();
                statusView.setText("Отключение...");
            }
        });
        devActions.addView(discBtn, new LayoutParams(0, dp(48), 1f));
        LayoutParams daLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        daLp.bottomMargin = dp(8);
        devicesPanel.addView(devActions, daLp);

        statusView = new TextView(context);
        statusView.setText("Нажми «Обновить» или «Поиск»");
        statusView.setTextColor(Theme.TEXT_DIM);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusView.setPadding(dp(4), 0, 0, dp(8));
        devicesPanel.addView(statusView);

        ScrollView devScroll = new ScrollView(context);
        devicesList = new LinearLayout(context);
        devicesList.setOrientation(VERTICAL);
        devScroll.addView(devicesList);
        devicesPanel.addView(devScroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        addView(devicesPanel, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        // --- CONTACTS PANEL ---
        contactsPanel = new LinearLayout(context);
        contactsPanel.setOrientation(VERTICAL);
        contactsPanel.setVisibility(GONE);

        LinearLayout cTop = new LinearLayout(context);
        cTop.setOrientation(HORIZONTAL);
        cTop.setGravity(Gravity.CENTER_VERTICAL);

        searchInput = new EditText(context);
        searchInput.setHint("Поиск контакта...");
        searchInput.setHintTextColor(Theme.TEXT_DIM);
        searchInput.setTextColor(Theme.TEXT_MAIN);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        searchInput.setSingleLine(true);
        searchInput.setBackground(roundRect(Theme.BG_CARD, Theme.R_CHIP, Theme.STROKE_SUBTLE));
        searchInput.setPadding(dp(12), 0, dp(12), 0);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderContacts(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        LayoutParams siLp = new LayoutParams(0, dp(48), 1f);
        siLp.rightMargin = dp(8);
        cTop.addView(searchInput, siLp);

        syncBtn = makeBtn("Загрузить", theme.accent, theme.accentText, 14);
        syncBtn.setPadding(dp(16), 0, dp(16), 0);
        syncBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                contacts.clear();
                renderContacts();
                contactsStatusView.setText("Синхронизация записной книжки...");
                PhoneLayout.this.goc.loadContactsFromPhone();
            }
        });
        cTop.addView(syncBtn, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(48)));
        LayoutParams ctLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        ctLp.bottomMargin = dp(8);
        contactsPanel.addView(cTop, ctLp);

        contactsStatusView = new TextView(context);
        contactsStatusView.setText("Нажми «Загрузить», чтобы подтянуть контакты с телефона");
        contactsStatusView.setTextColor(Theme.TEXT_DIM);
        contactsStatusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        contactsStatusView.setPadding(dp(4), 0, 0, dp(8));
        contactsPanel.addView(contactsStatusView);

        android.widget.ListView contactsList = new android.widget.ListView(context);
        contactsList.setDivider(null);
        contactsList.setDividerHeight(dp(8));
        contactsList.setAdapter(contactAdapter);
        contactsPanel.addView(contactsList, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        addView(contactsPanel, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        applyTheme();
    }

    @Override
    protected void onBeforeBack() { stopScan(); }

    public void stopScan() {
        removeCallbacks(emptyTimeout);
        if (scanning) {
            scanning = false;
            goc.stopSearch();
            updateScanBtn();
        }
    }

    @Override
    public void onOpen() {
        setConnected(audioConnected);
        goc.fetchLocalInfo(new GocBridge.LocalInfoCallback() {
            @Override
            public void onInfo(final String name, final String pin) {
                post(new Runnable() {
                    @Override
                    public void run() {
                        currentLocalName = (name == null || name.length() == 0) ? "Ford_Focus" : name;
                        currentPinCode = (pin == null || pin.length() == 0) ? "0000" : pin;
                    }
                });
            }
        });
        refreshDevices();
        if (contacts.isEmpty()) {
            goc.fetchCachedContacts();
        }
    }

    @Override
    public void applyTheme() {
        syncBtn.setBackground(roundRect(Theme.BG_BTN, Theme.R_CHIP, Theme.STROKE_SUBTLE));
        syncBtn.setTextColor(Theme.TEXT_MAIN);
        renderDevices();
        selectSubTab(activeSubTab);
        updateScanBtn();
    }

    private void showBtIdentityDialog() {
        Context ctx = getContext();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(VERTICAL);
        int pad = dp(18);
        box.setPadding(pad, dp(12), pad, dp(4));

        TextView nameLbl = new TextView(ctx);
        nameLbl.setText("Имя Bluetooth");
        nameLbl.setTextColor(Theme.TEXT_DIM);
        nameLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        box.addView(nameLbl);

        final EditText nameInput = new EditText(ctx);
        nameInput.setSingleLine(true);
        nameInput.setText(currentLocalName);
        nameInput.setHint("Например: Ford_Focus");
        box.addView(nameInput);

        TextView pinLbl = new TextView(ctx);
        pinLbl.setText("PIN-код (4 цифры)");
        pinLbl.setTextColor(Theme.TEXT_DIM);
        pinLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        pinLbl.setPadding(0, dp(10), 0, 0);
        box.addView(pinLbl);

        final EditText pinInput = new EditText(ctx);
        pinInput.setSingleLine(true);
        pinInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        pinInput.setText(currentPinCode);
        pinInput.setHint("0000");
        box.addView(pinInput);

        PanelDialog editor = new PanelDialog(ctx, theme)
            .setTitle("Настройки Bluetooth")
            .setView(box)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", null).show();
        editor.positiveButton().setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim();
            String pin = pinInput.getText().toString().trim();
            if (name.isEmpty()) { nameInput.setError("Введите имя"); return; }
            if (!pin.matches("[0-9]{4}")) { pinInput.setError("Введите четыре цифры"); return; }
            if (!name.equals(currentLocalName)) goc.setLocalName(name, null);
            if (!pin.equals(currentPinCode)) goc.setPinCode(pin, null);
            currentLocalName = name;
            currentPinCode = pin;
            editor.dismiss();
        });
    }

    private void selectSubTab(int idx) {
        activeSubTab = idx;
        devicesPanel.setVisibility(idx == 0 ? VISIBLE : GONE);
        contactsPanel.setVisibility(idx == 1 ? VISIBLE : GONE);
        tabDevicesBtn.setBackground(roundRect(idx == 0 ? theme.accent : Theme.BG_BTN, Theme.R_CHIP, 0));
        tabDevicesBtn.setTextColor(idx == 0 ? theme.accentText : Theme.TEXT_MAIN);
        tabContactsBtn.setBackground(roundRect(idx == 1 ? theme.accent : Theme.BG_BTN, Theme.R_CHIP, 0));
        tabContactsBtn.setTextColor(idx == 1 ? theme.accentText : Theme.TEXT_MAIN);
    }

    private void updateScanBtn() {
        scanBtn.setText(scanning ? "Стоп" : "Поиск");
        scanBtn.setBackground(roundRect(scanning ? 0xFF3E181A : theme.accent, Theme.R_CHIP, 0));
        scanBtn.setTextColor(scanning ? 0xFFFF8A8D : theme.accentText);
    }

    private boolean audioConnected;
    public void setConnected(boolean connected) {
        audioConnected = connected;
        discBtn.setVisibility(connected && goc.isConnected() ? VISIBLE : GONE);
        localInfoView.setEnabled(goc.isConnected());
        localInfoView.setAlpha(localInfoView.isEnabled() ? 1f : .45f);
        syncBtn.setEnabled(goc.isConnected());
        syncBtn.setAlpha(syncBtn.isEnabled() ? 1f : .45f);
        contactAdapter.notifyDataSetChanged();
        if (contacts.isEmpty()) renderContacts();
        scanBtn.setEnabled(goc.isConnected());
        scanBtn.setAlpha(scanBtn.isEnabled() ? 1f : .45f);
    }

    private final Runnable emptyTimeout = () -> showEmptyState();
    private void showEmptyState() {
        if (devicesMap.isEmpty() && !scanning)
            statusView.setText("Нет сохранённых устройств. Нажмите «Поиск»");
    }

    private void refreshDevices() {
        removeCallbacks(emptyTimeout);
        setConnected(audioConnected);
        if (!goc.isConnected()) {
            statusView.setText("Служба Bluetooth недоступна. Повторите обновление позже");
            return;
        }
        if (scanning) return;
        postDelayed(emptyTimeout, 4000);
        devicesMap.clear();
        renderDevices();
        statusView.setText("Запрос списка устройств...");
        goc.requestPairedDevices();
    }

    public void onDeviceRecord(String name, String address, boolean paired, int pairIndex) {
        if (address == null || address.length() == 0) return;
        BtItem existing = devicesMap.get(address);
        if (existing != null && existing.paired && !paired) return;
        devicesMap.put(address, new BtItem(name, address, paired, pairIndex));
        statusView.setText("Найдено устройств: " + devicesMap.size());
        renderDevices();
    }

    public void onDiscoveryFinished() {
        removeCallbacks(emptyTimeout);
        scanning = false;
        updateScanBtn();
        statusView.setText("Поиск завершён • устройств: " + devicesMap.size());
    }

    public void onContact(String name, String number) {
        if (number == null || number.trim().length() == 0) return;
        contacts.add(new ContactItem(name == null || name.length() == 0 ? number : name, number.trim()));
        contactsStatusView.setText("Контактов: " + contacts.size());
        if (searchInput.length() == 0) {
            filtered.add(contacts.get(contacts.size()-1));
            contactAdapter.notifyDataSetChanged();
        } else renderContacts();
    }

    public void onContactsSyncFinished() {
        contactsStatusView.setText("Загружено контактов: " + contacts.size());
        renderContacts();
    }

    private void renderDevices() {
        devicesList.removeAllViews();
        if (devicesMap.isEmpty()) return;
        for (final BtItem item : devicesMap.values()) {
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(roundRect(Theme.BG_CARD, Theme.R_CHIP, Theme.STROKE_SUBTLE));
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            LinearLayout info = new LinearLayout(getContext());
            info.setOrientation(VERTICAL);
            TextView n = new TextView(getContext());
            n.setText(item.name);
            n.setTextColor(Theme.TEXT_MAIN);
            n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            n.setTypeface(Typeface.DEFAULT_BOLD);
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(n);

            TextView a = new TextView(getContext());
            a.setText((item.paired ? "Сохранено • " : "Найдено • ") + item.address);
            a.setTextColor(Theme.TEXT_DIM);
            a.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            info.addView(a);

            info.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    statusView.setText("Подключение к " + item.name + "...");
                    goc.connectA2dp(item.address);
                }
            });
            row.addView(info, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

            TextView cBtn = makeBtn("Подкл.", theme.accent, theme.accentText, 14);
            cBtn.setPadding(dp(12), 0, dp(12), 0);
            cBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    statusView.setText("Подключение к " + item.name + "...");
                    goc.connectA2dp(item.address);
                }
            });
            row.addView(cBtn, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(48)));

            if (item.paired && item.pairIndex >= 0) {
                TextView del = makeBtn("×", 0xFF3E181A, 0xFFFF8A8D, 14);
                del.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        new PanelDialog(getContext(), theme).setTitle("Забыть устройство?")
                            .setMessage(item.name).setNegativeButton("Отмена", null)
                            .setPositiveButton("Забыть", (d,w) -> {
                                if (devicesMap.get(item.address) != item) return;
                                goc.deletePairedDevice(item.pairIndex);
                                devicesMap.remove(item.address);
                                renderDevices();
                                statusView.setText("Сохранено устройств: " + devicesMap.size());
                            }).show();
                    }
                });
                LayoutParams dlp = new LayoutParams(dp(48), dp(48));
                dlp.leftMargin = dp(8);
                row.addView(del, dlp);
            }

            LayoutParams rlp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            devicesList.addView(row, rlp);
        }
    }

    private final List<ContactItem> filtered = new ArrayList<>();
    private final android.widget.BaseAdapter contactAdapter = new android.widget.BaseAdapter() {
        public int getCount() { return filtered.size(); }
        public ContactItem getItem(int i) { return filtered.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View reuse, android.view.ViewGroup parent) {
            ContactRow row = reuse == null ? new ContactRow() : (ContactRow)reuse;
            row.bind(getItem(i));
            return row;
        }
    };

    private final class ContactRow extends LinearLayout {
        private final TextView name, number, call;
        private ContactItem item;
        ContactRow() {
            super(PhoneLayout.this.getContext());
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(12),dp(8),dp(12),dp(8));
            setBackground(roundRect(Theme.BG_CARD,Theme.R_CHIP,Theme.STROKE_SUBTLE));
            LinearLayout info = new LinearLayout(getContext());
            info.setOrientation(VERTICAL);
            name = new TextView(getContext());
            name.setTextColor(Theme.TEXT_MAIN);
            name.setTextSize(16);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(name);
            number = new TextView(getContext());
            number.setTextColor(Theme.TEXT_DIM);
            number.setTextSize(14);
            info.addView(number);
            addView(info,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1));
            call = makeBtn("Вызов",0xFF1E7E34,Theme.TEXT_MAIN,14);
            call.setOnClickListener(v -> {
                if (!goc.isConnected()) return;
                contactsStatusView.setText("Набор: " + item.name + "…");
                goc.dial(item.number);
            });
            addView(call,new LayoutParams(dp(104),dp(48)));
        }
        void bind(ContactItem c) {
            item = c;
            name.setText(c.name);
            number.setText(c.number);
            call.setEnabled(goc.isConnected());
            call.setAlpha(call.isEnabled() ? 1f : .45f);
            call.setContentDescription("Вызов " + c.name);
        }
    }

    private void renderContacts() {
        String q = searchInput.getText().toString().trim().toLowerCase(Locale.getDefault());
        filtered.clear();
        for (ContactItem c : contacts) {
            if (q.isEmpty() || c.name.toLowerCase(Locale.getDefault()).contains(q) || c.number.contains(q))
                filtered.add(c);
        }
        contactAdapter.notifyDataSetChanged();
        if (!q.isEmpty()) contactsStatusView.setText("Найдено: " + filtered.size());
        else if (!contacts.isEmpty()) contactsStatusView.setText("Контактов: " + contacts.size());
        else contactsStatusView.setText(goc.isConnected() ? "Нажми «Загрузить» для синхронизации" : "Служба Bluetooth недоступна");
    }

    private TextView makeBtn(String label, int bg, int fg, int sp) {
        TextView tv = UiFactory.makeControlButton(getContext(), label, bg, fg, sp);
        return tv;
    }

    private GradientDrawable roundRect(int color, int radiusDp, int strokeColor) {
        return UiFactory.roundRect(getContext(), color, radiusDp, strokeColor);
    }

    private int dp(int v) {
        return UiFactory.dp(getContext(), v);
    }
}
