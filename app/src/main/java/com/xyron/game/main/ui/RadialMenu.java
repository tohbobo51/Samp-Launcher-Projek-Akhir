package com.xyron.game.main.ui;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;

import com.xyron.game.main.SAMP;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * Menu lingkaran bergaya RP dengan 3 halaman:
 * Utama (HP, Inventory, Kendaraan, Fashion, KTP/Lisensi, Dokumen, Invoice),
 * Dokumen (KTA, BPJS, SKS, Berikut), dan Kendaraan (Trunk, Hood, Light, Bagasi, Kunci, Close).
 */
public class RadialMenu {

    public static boolean menuVisible = false;

    private enum Page {
        MAIN,
        DOCUMENT,
        VEHICLE
    }

    private final Activity activity;
    private final FrameLayout container;
    private final RadialWheelView wheelView;
    private Page currentPage = Page.MAIN;

    native void sendCommand(byte[] str);

    public RadialMenu(Activity activity) {
        this.activity = activity;
        this.container = new FrameLayout(activity);
        this.wheelView = new RadialWheelView(activity);
        this.container.addView(wheelView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        activity.addContentView(container, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        this.container.setVisibility(View.GONE);
        menuVisible = false;

        wheelView.setListener(new RadialWheelView.Listener() {
            @Override
            public void onItemSelected(RadialWheelView.WheelItem item) {
                handleAction(item.id);
            }

            @Override
            public void onCloseRequested() {
                if (currentPage != Page.MAIN) {
                    showPage(Page.MAIN);
                } else {
                    hide();
                }
            }
        });
    }

    private List<RadialWheelView.WheelItem> mainItems() {
        return Arrays.asList(
                new RadialWheelView.WheelItem("hp", "HP", "Smartphone", "phone"),
                new RadialWheelView.WheelItem("inv", "Inventory", "Inventory", "bag"),
                new RadialWheelView.WheelItem("veh", "Kendaraan", "Kendaraan", "car"),
                new RadialWheelView.WheelItem("fashion", "Fashion", "Fashion & Pakaian", "shirt"),
                new RadialWheelView.WheelItem("ktp", "KTP/Lisensi", "KTP / Lisensi", "id"),
                new RadialWheelView.WheelItem("doc", "Dokumen", "Dokumen", "folder"),
                new RadialWheelView.WheelItem("invoice", "Invoice", "Invoice", "invoice")
        );
    }

    private List<RadialWheelView.WheelItem> documentItems() {
        return Arrays.asList(
                new RadialWheelView.WheelItem("doc_kta_see", "Lihat Kartu Tanda Anggota (KTA)", "Lihat Kartu Tanda Anggota (KTA)", "id"),
                new RadialWheelView.WheelItem("doc_kta_show", "Perlihatkan KTA", "Perlihatkan Kartu Tanda Anggota", "id"),
                new RadialWheelView.WheelItem("doc_bpjs_see", "Lihat Kartu BPJS", "Lihat Kartu BPJS", "heart_card"),
                new RadialWheelView.WheelItem("doc_bpjs_show", "Perlihatkan Kartu BPJS", "Perlihatkan Kartu BPJS", "heart_card"),
                new RadialWheelView.WheelItem("doc_sks_see", "Lihat Surat Keterangan Sehat (SKS)", "Lihat Surat Keterangan Sehat (SKS)", "doc"),
                new RadialWheelView.WheelItem("doc_sks_show", "Perlihatkan SKS", "Perlihatkan Surat Keterangan Sehat", "doc"),
                new RadialWheelView.WheelItem("back_main", "Kembali", "Kembali ke Menu Utama", "back")
        );
    }

    private List<RadialWheelView.WheelItem> vehicleItems() {
        return Arrays.asList(
                new RadialWheelView.WheelItem("veh_trunk", "Trunk", "Buka / Tutup Trunk", "bag"),
                new RadialWheelView.WheelItem("veh_hood", "Hood", "Buka / Tutup Hood", "hood"),
                new RadialWheelView.WheelItem("veh_light", "Light", "Lampu Kendaraan", "light"),
                new RadialWheelView.WheelItem("veh_bagasi", "Bagasi", "Bagasi Kendaraan", "bag"),
                new RadialWheelView.WheelItem("veh_lock", "Kunci", "Kunci Kendaraan", "lock"),
                new RadialWheelView.WheelItem("back_main", "Kembali", "Kembali ke Menu Utama", "back")
        );
    }

    private void showPage(Page page) {
        currentPage = page;
        if (page == Page.DOCUMENT) {
            wheelView.setItems(documentItems(), 0);
        } else if (page == Page.VEHICLE) {
            wheelView.setItems(vehicleItems(), 0);
        } else {
            wheelView.setItems(mainItems(), 0);
        }
    }

    private void dispatchCmd(String cmd) {
        try {
            sendCommand(cmd.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
        }
    }

    private void handleAction(String id) {
        switch (id) {
            case "hp":
                hide();
                if (activity instanceof SAMP) {
                    ((SAMP) activity).showPhoneOverlay();
                } else {
                    dispatchCmd("/app phone");
                }
                break;
            case "inv":
                hide();
                if (activity instanceof SAMP) {
                    ((SAMP) activity).showInventoryOverlay();
                } else {
                    dispatchCmd("/app inv");
                }
                break;
            case "veh":
                showPage(Page.VEHICLE);
                break;
            case "doc":
                showPage(Page.DOCUMENT);
                break;
            case "back_main":
                showPage(Page.MAIN);
                break;
            case "fashion":
                hide();
                dispatchCmd("/app fashion");
                break;
            case "ktp":
                hide();
                dispatchCmd("/app doc");
                break;
            case "invoice":
                hide();
                dispatchCmd("/app invoice");
                break;
            case "doc_kta_see":
                hide();
                dispatchCmd("/app kta_see");
                break;
            case "doc_kta_show":
                hide();
                dispatchCmd("/app kta_show");
                break;
            case "doc_bpjs_see":
                hide();
                dispatchCmd("/app bpjs_see");
                break;
            case "doc_bpjs_show":
                hide();
                dispatchCmd("/app bpjs_show");
                break;
            case "doc_sks_see":
                hide();
                dispatchCmd("/app sks_see");
                break;
            case "doc_sks_show":
                hide();
                dispatchCmd("/app sks_show");
                break;
            case "veh_trunk":
                hide();
                dispatchCmd("/app trunk");
                break;
            case "veh_hood":
                hide();
                dispatchCmd("/app hood");
                break;
            case "veh_light":
                hide();
                dispatchCmd("/app lights");
                break;
            case "veh_bagasi":
                hide();
                dispatchCmd("/app bagasi");
                break;
            case "veh_lock":
                hide();
                dispatchCmd("/app lock");
                break;
            default:
                hide();
                break;
        }
    }

    public void show() {
        if (!menuVisible && !RadialVehicles.menuVisibleV) {
            showPage(Page.MAIN);
            container.setVisibility(View.VISIBLE);
            container.bringToFront();
            menuVisible = true;
        }
    }

    public void hide() {
        if (menuVisible) {
            container.setVisibility(View.GONE);
            menuVisible = false;
            currentPage = Page.MAIN;
        }
    }
}
