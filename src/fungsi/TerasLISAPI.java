/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package fungsi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.swing.JOptionPane;
import fungsi.akses;

/**
 *
 * @author TERAS Integration
 */
public class TerasLISAPI {

    private final ObjectMapper mapper = new ObjectMapper();
    private String token = "";
    private final Connection koneksi = koneksiDB.condb();
    private final sekuel Sequel = new sekuel();

    public TerasLISAPI() {
    }

    /**
     * Authenticate dan mendapatkan token dari TERAS
     * @return token jika sukses, empty string jika gagal
     */
    public String authenticate() {
        try {
            // Validasi konfigurasi
            String terasURL = koneksiDB.TERASURL();
            String terasUser = koneksiDB.TERASUSER();
            String terasSecret = koneksiDB.TERASSECRET();
            String terasCID = koneksiDB.TERASCID();

            if (terasURL == null || terasURL.isEmpty()) {
                JOptionPane.showMessageDialog(null, "Konfigurasi TERASURL tidak ditemukan di database.xml");
                return "";
            }
            if (terasUser == null || terasUser.isEmpty()) {
                JOptionPane.showMessageDialog(null, "Konfigurasi TERASUSER tidak ditemukan di database.xml");
                return "";
            }
            if (terasSecret == null || terasSecret.isEmpty()) {
                JOptionPane.showMessageDialog(null, "Konfigurasi TERASSECRET tidak ditemukan di database.xml");
                return "";
            }
            if (terasCID == null || terasCID.isEmpty()) {
                JOptionPane.showMessageDialog(null, "Konfigurasi TERASCID tidak ditemukan di database.xml");
                return "";
            }

            System.out.println("Melakukan autentikasi ke TERAS LIS...");

            URL url = new URL(terasURL);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");

            // Set headers sesuai Postman
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Accept-Encoding", "gzip, deflate, br");
            conn.setRequestProperty("Connection", "keep-alive");

            conn.setRequestProperty("x-user", terasUser);
            conn.setRequestProperty("x-secret", terasSecret);
            conn.setRequestProperty("x-mod", "auth");
            conn.setRequestProperty("x-cid", terasCID);

            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);

            int responseCode = conn.getResponseCode();

            if (responseCode == HttpURLConnection.HTTP_OK) {
                BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                String inputLine;
                StringBuilder response = new StringBuilder();

                while ((inputLine = in.readLine()) != null) {
                    response.append(inputLine);
                }
                in.close();

                // Parse response untuk mendapatkan token
                JsonNode root = mapper.readTree(response.toString());
                if (root.has("token")) {
                    token = root.get("token").asText();
                    System.out.println("Autentikasi TERAS berhasil");
                    return token;
                } else if (root.has("message")) {
                    String errorMsg = "Autentikasi gagal: " + root.get("message").asText();
                    System.out.println(errorMsg);
                    JOptionPane.showMessageDialog(null, errorMsg);
                } else {
                    System.out.println("Response tidak mengandung token atau message");
                    JOptionPane.showMessageDialog(null, "Response tidak valid: " + response.toString());
                }
            } else {
                // Baca error response
                String errorMsg = "HTTP Error " + responseCode;

                try {
                    if (conn.getErrorStream() != null) {
                        BufferedReader errorReader = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
                        String errorLine;
                        StringBuilder errorResponse = new StringBuilder();
                        while ((errorLine = errorReader.readLine()) != null) {
                            errorResponse.append(errorLine);
                        }
                        errorReader.close();

                        if (errorResponse.length() > 0) {
                            errorMsg += ": " + errorResponse.toString();
                        }
                    } else {
                        errorMsg += ": No error details from server";
                    }
                } catch (Exception e) {
                    errorMsg += ": Error reading error stream - " + e.getMessage();
                }

                System.out.println(errorMsg);
                JOptionPane.showMessageDialog(null, errorMsg);
            }
            conn.disconnect();
        } catch (Exception e) {
            System.out.println("Error authenticate: " + e);
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error saat autentikasi: " + e.getMessage());
        }
        return "";
    }

    /**
     * Kirim order permintaan lab ke TERAS
     * @param noPermintaan nomor order permintaan lab
     * @return true jika sukses, false jika gagal
     */
    public boolean kirimOrder(String noPermintaan) {
        try {
            // Autentikasi dulu untuk mendapatkan token
            if (token.isEmpty()) {
                System.out.println("Token kosong, melakukan autentikasi...");
                token = authenticate();
                if (token.isEmpty()) {
                    JOptionPane.showMessageDialog(null, "Gagal mendapatkan token autentikasi");
                    return false;
                }
            }

            // Ambil data permintaan lab dari database
            System.out.println("=== Mulai build request order ===");
            ObjectNode jsonRequest = buildOrderRequest(noPermintaan);
            if (jsonRequest == null) {
                System.out.println("ERROR: buildOrderRequest return null");
                JOptionPane.showMessageDialog(null, "Gagal membuat request order");
                return false;
            }

            System.out.println("Request order berhasil dibuat (panjang: " + jsonRequest.toString().length() + " chars)");
            System.out.println("=== JSON Request FULL ===");
            System.out.println(jsonRequest.toString());
            System.out.println("=== END JSON Request ===");

            System.out.println("Mengirim request ke TERAS...");
            // Kirim request ke TERAS
            URL url = new URL(koneksiDB.TERASURL());
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");

            // Set headers sesuai Postman
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Connection", "keep-alive");

            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("x-token", token);
            conn.setRequestProperty("x-mod", "order");
            conn.setDoOutput(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);

            System.out.println("Mengirim order ke TERAS LIS...");

            // Kirim JSON request
            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = jsonRequest.toString().getBytes(StandardCharsets.UTF_8);
                System.out.println("Data size: " + input.length + " bytes");
                os.write(input, 0, input.length);
                System.out.println("Data terkirim, menunggu response...");
            }

            int responseCode = conn.getResponseCode();
            System.out.println("Response Code: " + responseCode);

            if (responseCode == HttpURLConnection.HTTP_OK) {
                BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                String inputLine;
                StringBuilder response = new StringBuilder();

                while ((inputLine = in.readLine()) != null) {
                    response.append(inputLine);
                }
                in.close();

                System.out.println("=== Response dari TERAS ===");
                System.out.println(response.toString());
                System.out.println("=== END Response ===");

                JsonNode root = mapper.readTree(response.toString());

                // Cek response dari TERAS
                if (root.has("status")) {
                    int statusCode = root.get("status").asInt();
                    String noLab = root.has("no_lab") ? root.get("no_lab").asText() : "";
                    String pesan = root.has("pesan") ? root.get("pesan").asText() :
                                  (root.has("message") ? root.get("message").asText() : "Berhasil kirim order ke TERAS");
                    String id = root.has("id") ? root.get("id").asText() : "";

                    // Cek sukses berdasarkan status code atau kata "created" dalam pesan (sesuai PHP)
                    boolean isSukses = (statusCode >= 200 && statusCode < 300) ||
                                      (pesan.toLowerCase().contains("created"));

                    if (isSukses) {
                        // Sukses kirim order, tidak perlu update database
                        String message = "✓ SUKSES KIRIM ORDER KE TERAS!\n\n";
                        message += "Status: " + statusCode + "\n";
                        message += "Pesan: " + pesan + "\n";
                        if (!noLab.isEmpty()) {
                            message += "No. Lab TERAS: " + noLab + "\n";
                        }
                        if (!id.isEmpty()) {
                            message += "ID Order: " + id + "\n";
                        }
                        message += "\n✓ Data berhasil terkirim ke TERAS LIS";

                        JOptionPane.showMessageDialog(null, message, "Sukses", JOptionPane.INFORMATION_MESSAGE);
                        System.out.println("===== SUKSES KIRIM ORDER =====");
                        System.out.println("No.Lab TERAS: " + noLab);
                        System.out.println("Status: " + statusCode);
                        System.out.println("Pesan: " + pesan);
                        System.out.println("==============================");
                        return true;
                    } else if (statusCode == 403 && pesan.contains("order Update")) {
                        // WORKAROUND: Server TERAS bug - selalu return "order Update"
                        System.out.println("WARNING: Server TERAS return 'order Update' (kemungkinan bug server)");
                        if (!id.isEmpty()) {
                            System.out.println("Order ID dari TERAS: " + id);
                        }

                        String warningMsg = "⚠ DATA TERKIRIM KE TERAS\n\n";
                        warningMsg += "Status: " + statusCode + "\n";
                        warningMsg += "Pesan: " + pesan + "\n";
                        if (!id.isEmpty()) {
                            warningMsg += "ID Order: " + id + "\n";
                        }
                        warningMsg += "\n⚠ PERHATIAN: Server TERAS return 'order Update'\n";
                        warningMsg += "Silakan cek di dashboard TERAS untuk memastikan order masuk.\n";
                        warningMsg += "Jika order tidak masuk, hubungi tim TERAS.";

                        JOptionPane.showMessageDialog(null, warningMsg, "Warning", JOptionPane.WARNING_MESSAGE);

                        // Return true agar tidak dianggap error
                        return true;
                    } else {
                        // Status error lainnya
                        String errorMsg = "✗ GAGAL KIRIM ORDER\n\n";
                        errorMsg += "Status: " + statusCode + "\n";
                        errorMsg += "Pesan: " + pesan + "\n";
                        if (!id.isEmpty()) {
                            errorMsg += "ID: " + id + "\n";
                        }
                        errorMsg += "\nSilakan cek data dan coba lagi.";

                        JOptionPane.showMessageDialog(null, errorMsg, "Error", JOptionPane.ERROR_MESSAGE);
                        System.out.println("===== ERROR KIRIM ORDER =====");
                        System.out.println("Status: " + statusCode);
                        System.out.println("Pesan: " + pesan);
                        System.out.println("=============================");
                    }
                } else if (root.has("no_lab")) {
                    // Jika tidak ada status tapi ada no_lab, anggap sukses
                    String noLab = root.get("no_lab").asText();
                    String pesan = root.has("pesan") ? root.get("pesan").asText() : "Berhasil kirim order ke TERAS";

                    // Sukses, tidak perlu update database
                    String message = "✓ SUKSES KIRIM ORDER KE TERAS!\n\n";
                    message += "Pesan: " + pesan + "\n";
                    message += "No. Lab TERAS: " + noLab + "\n";
                    message += "\n✓ Data berhasil terkirim ke TERAS LIS";

                    JOptionPane.showMessageDialog(null, message, "Sukses", JOptionPane.INFORMATION_MESSAGE);
                    System.out.println("===== SUKSES KIRIM ORDER =====");
                    System.out.println("No.Lab TERAS: " + noLab);
                    System.out.println("Pesan: " + pesan);
                    System.out.println("==============================");
                    return true;
                } else {
                    JOptionPane.showMessageDialog(null, "Response: " + response.toString());
                }
            } else {
                // Baca error response
                String errorMsg = "HTTP Error " + responseCode;

                try {
                    if (conn.getErrorStream() != null) {
                        BufferedReader errorReader = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
                        String errorLine;
                        StringBuilder errorResponse = new StringBuilder();
                        while ((errorLine = errorReader.readLine()) != null) {
                            errorResponse.append(errorLine);
                        }
                        errorReader.close();

                        if (errorResponse.length() > 0) {
                            errorMsg += ": " + errorResponse.toString();
                        }
                    } else {
                        errorMsg += ": No error details from server";
                    }
                } catch (Exception e) {
                    errorMsg += ": Error reading error stream - " + e.getMessage();
                }

                System.out.println(errorMsg);
                JOptionPane.showMessageDialog(null, errorMsg);

                // Jika error 403, token mungkin expired, reset token
                if (responseCode == 403) {
                    System.out.println("Token expired atau invalid, reset token");
                    token = "";
                }
            }

            conn.disconnect();
        } catch (java.net.SocketException e) {
            System.out.println("Error SocketException kirimOrder: " + e);
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error koneksi ke server TERAS: " + e.getMessage());
        } catch (java.io.IOException e) {
            System.out.println("Error IOException kirimOrder: " + e);
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error I/O saat kirim order: " + e.getMessage());
        } catch (Exception e) {
            System.out.println("Error Exception kirimOrder: " + e);
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error saat kirim order: " + e.getMessage());
        }
        return false;
    }

    /**
     * Build JSON request untuk kirim order ke TERAS
     * @param noPermintaan nomor order permintaan lab
     * @return ObjectNode JSON request
     */
    private ObjectNode buildOrderRequest(String noPermintaan) {
        try {
            ObjectNode root = mapper.createObjectNode();

            // Query data permintaan lab
            String sql = "SELECT pl.noorder, pl.no_rawat, pl.tgl_permintaan, pl.jam_permintaan, "
                    + "pl.tgl_sampel, pl.jam_sampel, pl.dokter_perujuk, pl.diagnosa_klinis, "
                    + "pl.informasi_tambahan, pl.status, rp.no_rkm_medis, rp.kd_poli, rp.status_lanjut, rp.kd_pj, "
                    + "p.nm_pasien, p.jk, p.tgl_lahir, p.alamat, p.no_tlp, p.no_ktp, p.no_peserta, "
                    + "d.nm_dokter, pol.nm_poli, pj.id AS id_penjab "
                    + "FROM permintaan_lab pl "
                    + "INNER JOIN reg_periksa rp ON pl.no_rawat = rp.no_rawat "
                    + "INNER JOIN pasien p ON rp.no_rkm_medis = p.no_rkm_medis "
                    + "INNER JOIN dokter d ON pl.dokter_perujuk = d.kd_dokter "
                    + "INNER JOIN poliklinik pol ON rp.kd_poli = pol.kd_poli "
                    + "INNER JOIN penjab pj ON rp.kd_pj = pj.kd_pj "
                    + "WHERE pl.noorder = ?";

            PreparedStatement ps = koneksi.prepareStatement(sql);
            ps.setString(1, noPermintaan);
            ResultSet rs = ps.executeQuery();

            if (rs.next()) {
                // Data Pasien
                ObjectNode dataPasien = mapper.createObjectNode();

                // no_rekam menggunakan STRING sesuai server production
                dataPasien.put("no_rekam", rs.getString("no_rkm_medis"));
                dataPasien.put("no_ref", rs.getString("no_ktp") != null ? rs.getString("no_ktp") : "");
                dataPasien.put("no_bpjs", rs.getString("no_peserta") != null ? rs.getString("no_peserta") : "");

                String jenisKelamin = rs.getString("jk");
                String sebutan = jenisKelamin.equals("L") ? "Tn" : (jenisKelamin.equals("P") ? "Ny" : "");
                dataPasien.put("sebutan", sebutan);
                dataPasien.put("nama_pasien", rs.getString("nm_pasien"));
                dataPasien.put("jenis_kelamin", jenisKelamin.equals("L") ? "0" : "1");

                String tglLahir = rs.getString("tgl_lahir");
                dataPasien.put("tgl_lahir", tglLahir);

                // Hitung umur
                int[] umur = hitungUmur(tglLahir);
                dataPasien.put("y", umur[0]); // tahun
                dataPasien.put("m", umur[1]); // bulan
                dataPasien.put("d", umur[2]); // hari
                dataPasien.put("jam", 0);

                dataPasien.put("alamat", rs.getString("alamat") != null ? rs.getString("alamat") : "");
                dataPasien.put("telp", rs.getString("no_tlp") != null ? rs.getString("no_tlp") : "");

                root.set("data_pasien", dataPasien);

                // Data Order
                ObjectNode dataOrder = mapper.createObjectNode();

                // status_pasien pakai id dari tabel penjab
                String statusPasien = rs.getString("id_penjab");
                dataOrder.put("status_pasien", statusPasien);

                // ruang - untuk ranap ambil kd_bangsal, untuk ralan ambil kd_poli
                String status = rs.getString("status");
                String ruang = rs.getString("kd_poli");
                if (status != null && status.equalsIgnoreCase("ranap")) {
                    // Cari kd_bangsal untuk ranap
                    String noRawat = rs.getString("no_rawat");
                    String sqlKamar = "SELECT kamar.kd_bangsal FROM kamar_inap "
                            + "INNER JOIN kamar ON kamar_inap.kd_kamar = kamar.kd_kamar "
                            + "WHERE kamar_inap.no_rawat = ? AND kamar_inap.tgl_keluar = '0000-00-00'";
                    PreparedStatement psKamar = koneksi.prepareStatement(sqlKamar);
                    psKamar.setString(1, noRawat);
                    ResultSet rsKamar = psKamar.executeQuery();
                    if (rsKamar.next()) {
                        ruang = rsKamar.getString("kd_bangsal");
                    }
                    rsKamar.close();
                    psKamar.close();
                }
                dataOrder.put("ruang", ruang);

                dataOrder.put("dokter_pengirim", rs.getString("dokter_perujuk"));

                // dokter_pk ambil dari set_pjlab sesuai PHP
                String dokterPK = rs.getString("dokter_perujuk"); // default
                String sqlPJLab = "SELECT kd_dokterlab FROM set_pjlab LIMIT 1";
                PreparedStatement psPJLab = koneksi.prepareStatement(sqlPJLab);
                ResultSet rsPJLab = psPJLab.executeQuery();
                if (rsPJLab.next()) {
                    dokterPK = rsPJLab.getString("kd_dokterlab");
                }
                rsPJLab.close();
                psPJLab.close();
                dataOrder.put("dokter_pk", dokterPK);

                dataOrder.put("bahasa", "id");
                dataOrder.put("diagnosa", rs.getString("diagnosa_klinis") != null ? rs.getString("diagnosa_klinis") : "");

                // Cito - cek dari informasi_tambahan apakah ada kata "cito"
                String infoTambahan = rs.getString("informasi_tambahan");
                int cito = 0;
                if (infoTambahan != null && infoTambahan.toLowerCase().contains("cito")) {
                    cito = 1;
                }
                dataOrder.put("cito", cito); // INTEGER - 0 atau 1

                // golongan pakai RJ/RI sesuai PHP
                String golongan = (status != null && status.equalsIgnoreCase("ralan")) ? "RJ" : "RI";
                dataOrder.put("golongan", golongan);

                root.set("data_order", dataOrder);

                // Pemeriksaan
                ArrayNode pemeriksaan = mapper.createArrayNode();

                String sqlDetail = "SELECT pdpl.id_template, tl.Pemeriksaan "
                        + "FROM permintaan_detail_permintaan_lab pdpl "
                        + "INNER JOIN template_laboratorium tl ON pdpl.id_template = tl.id_template "
                        + "WHERE pdpl.noorder = ?";

                PreparedStatement psDetail = koneksi.prepareStatement(sqlDetail);
                psDetail.setString(1, noPermintaan);
                ResultSet rsDetail = psDetail.executeQuery();

                while (rsDetail.next()) {
                    ObjectNode item = mapper.createObjectNode();

                    // id_pemeriksaan HARUS INTEGER sesuai dokumentasi TERAS
                    try {
                        item.put("id_pemeriksaan", Integer.parseInt(rsDetail.getString("id_template")));
                    } catch (NumberFormatException e) {
                        // Jika id_template bukan angka, pakai string
                        item.put("id_pemeriksaan", rsDetail.getString("id_template"));
                    }

                    item.put("status", "add");
                    pemeriksaan.add(item);
                }

                rsDetail.close();
                psDetail.close();

                root.set("pemeriksaan", pemeriksaan);

                // No Lab - kirim noorder sesuai implementasi PHP
                root.put("no_lab", rs.getString("noorder"));

                rs.close();
                ps.close();

                return root;
            } else {
                JOptionPane.showMessageDialog(null, "Data permintaan lab tidak ditemukan");
                rs.close();
                ps.close();
            }

        } catch (Exception e) {
            System.out.println("Error buildOrderRequest: " + e);
            JOptionPane.showMessageDialog(null, "Error saat membuat request: " + e.getMessage());
            e.printStackTrace();
        }
        return null;
    }

    /**
     * Hitung umur berdasarkan tanggal lahir
     * @param tglLahir tanggal lahir format yyyy-MM-dd
     * @return array [tahun, bulan, hari]
     */
    private int[] hitungUmur(String tglLahir) {
        int[] umur = new int[3];
        try {
            String[] lahir = tglLahir.split("-");
            int tahunLahir = Integer.parseInt(lahir[0]);
            int bulanLahir = Integer.parseInt(lahir[1]);
            int hariLahir = Integer.parseInt(lahir[2]);

            // Tanggal sekarang
            java.util.Calendar cal = java.util.Calendar.getInstance();
            int tahunSekarang = cal.get(java.util.Calendar.YEAR);
            int bulanSekarang = cal.get(java.util.Calendar.MONTH) + 1;
            int hariSekarang = cal.get(java.util.Calendar.DAY_OF_MONTH);

            // Hitung umur
            int tahun = tahunSekarang - tahunLahir;
            int bulan = bulanSekarang - bulanLahir;
            int hari = hariSekarang - hariLahir;

            if (hari < 0) {
                bulan--;
                hari += 30; // asumsi 30 hari per bulan
            }

            if (bulan < 0) {
                tahun--;
                bulan += 12;
            }

            umur[0] = tahun;
            umur[1] = bulan;
            umur[2] = hari;

        } catch (Exception e) {
            System.out.println("Error hitungUmur: " + e);
        }
        return umur;
    }

    /**
     * Ambil hasil pemeriksaan lab dari TERAS
     * @param noPermintaan nomor order permintaan lab
     * @return JsonNode hasil response dari TERAS, null jika gagal
     */
    public JsonNode ambilHasil(String noPermintaan) {
        try {
            // Autentikasi dulu untuk mendapatkan token
            if (token.isEmpty()) {
                token = authenticate();
                if (token.isEmpty()) {
                    JOptionPane.showMessageDialog(null, "Gagal mendapatkan token autentikasi");
                    return null;
                }
            }

            // Sesuai PHP: Strip prefix "PL" dari noorder untuk kirim ke TERAS
            String noLabTeras = noPermintaan.replace("PL", "");
            System.out.println("Memproses permintaan lab...");

            // Kirim request get hasil ke TERAS
            URL url = new URL(koneksiDB.TERASURL());
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");

            // Set headers sesuai Postman
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Connection", "keep-alive");

            conn.setRequestProperty("x-token", token);
            conn.setRequestProperty("x-mod", "get_hasil");
            conn.setRequestProperty("x-noo", noLabTeras);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);

            System.out.println("Mengambil hasil dari TERAS...");

            int responseCode = conn.getResponseCode();
            System.out.println("Response Code: " + responseCode);

            if (responseCode == HttpURLConnection.HTTP_OK) {
                BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                String inputLine;
                StringBuilder response = new StringBuilder();

                while ((inputLine = in.readLine()) != null) {
                    response.append(inputLine);
                }
                in.close();

                // System.out.println("Get Hasil Response: " + response.toString()); // Uncomment untuk debug (WARNING: berisi hasil lab sensitif)
                JsonNode root = mapper.readTree(response.toString());

                // Sesuai PHP: Cek format response dari TERAS
                if (root.has("pemeriksaan") && root.get("pemeriksaan").isObject()) {
                    JsonNode pemeriksaan = root.get("pemeriksaan");

                    // Cek apakah ada data pemeriksaan
                    if (pemeriksaan.size() > 0) {
                        System.out.println("Hasil ditemukan: " + pemeriksaan.size() + " pemeriksaan");

                        // Simpan hasil ke database
                        boolean berhasil = simpanHasilLab(noPermintaan, root);

                        if (berhasil) {
                            // Ambil info dari order
                            String noLab = root.has("order") && root.get("order").has("HID") ?
                                          root.get("order").get("HID").asText() : "";
                            String statusValidasi = root.has("order") && root.get("order").has("validasi_status") ?
                                                   root.get("order").get("validasi_status").asText() : "";
                            String validasiBy = root.has("order") && root.get("order").has("validasi_by") ?
                                               root.get("order").get("validasi_by").asText() : "";

                            String message = "✓ SUKSES AMBIL HASIL LAB DARI TERAS!\n\n";
                            message += "Jumlah Pemeriksaan: " + pemeriksaan.size() + "\n";
                            if (!noLab.isEmpty()) {
                                message += "No. Lab: " + noLab + "\n";
                            }
                            if (statusValidasi.equals("1")) {
                                message += "Status: Sudah divalidasi\n";
                                if (!validasiBy.isEmpty()) {
                                    message += "Validasi oleh: " + validasiBy + "\n";
                                }
                            }
                            message += "\n✓ Hasil lab berhasil disimpan ke database SIMRS";

                            JOptionPane.showMessageDialog(null, message, "Sukses Ambil Hasil", JOptionPane.INFORMATION_MESSAGE);
                            System.out.println("===== SUKSES AMBIL HASIL =====");
                            System.out.println("Jumlah pemeriksaan: " + pemeriksaan.size());
                            System.out.println("No Lab: " + noLab);
                            System.out.println("==============================");
                            return root;
                        } else {
                            String errorMsg = "✗ GAGAL MENYIMPAN HASIL LAB\n\n";
                            errorMsg += "Data berhasil diambil dari TERAS,\n";
                            errorMsg += "tetapi gagal disimpan ke database SIMRS.\n\n";
                            errorMsg += "Silakan cek log untuk detail error.";

                            JOptionPane.showMessageDialog(null, errorMsg, "Error", JOptionPane.ERROR_MESSAGE);
                            return null;
                        }
                    } else {
                        String infoMsg = "ℹ HASIL BELUM TERSEDIA\n\n";
                        infoMsg += "Pemeriksaan ditemukan tapi belum ada hasil.\n";
                        infoMsg += "Silakan tunggu hingga pemeriksaan selesai di laboratorium TERAS.";

                        JOptionPane.showMessageDialog(null, infoMsg, "Info", JOptionPane.INFORMATION_MESSAGE);
                        System.out.println("INFO: Hasil pemeriksaan belum tersedia");
                        return null;
                    }
                } else if (root.has("status")) {
                    // Handle response dengan status code
                    int status = root.get("status").asInt();
                    String pesan = root.has("pesan") ? root.get("pesan").asText() :
                                  (root.has("message") ? root.get("message").asText() : "");

                    if (status == 1) {
                        // Status 1 = sukses tapi mungkin belum ada hasil
                        String infoMsg = "ℹ HASIL BELUM TERSEDIA\n\n";
                        infoMsg += "Status: " + status + "\n";
                        infoMsg += "Pesan: " + pesan + "\n\n";
                        infoMsg += "Silakan tunggu hingga pemeriksaan selesai di laboratorium TERAS.";

                        JOptionPane.showMessageDialog(null, infoMsg, "Info", JOptionPane.INFORMATION_MESSAGE);
                    } else {
                        String errorMsg = "✗ GAGAL AMBIL HASIL\n\n";
                        errorMsg += "Status: " + status + "\n";
                        errorMsg += "Pesan: " + pesan + "\n\n";
                        errorMsg += "Silakan cek status order di dashboard TERAS.";

                        JOptionPane.showMessageDialog(null, errorMsg, "Error", JOptionPane.ERROR_MESSAGE);
                    }
                    System.out.println("Status response: " + status + " - " + pesan);
                    return null;
                } else {
                    // Format tidak dikenali, tampilkan raw response
                    String errorMsg = "✗ FORMAT RESPONSE TIDAK SESUAI\n\n";
                    errorMsg += "Response dari TERAS tidak sesuai format yang diharapkan.\n\n";
                    errorMsg += "Preview response:\n";
                    errorMsg += response.toString().substring(0, Math.min(200, response.toString().length())) + "...";

                    JOptionPane.showMessageDialog(null, errorMsg, "Error", JOptionPane.ERROR_MESSAGE);
                    System.out.println("ERROR: Format response tidak dikenali");
                    System.out.println("Response: " + response.toString());
                    return null;
                }
            } else {
                // Baca error response
                String errorMsg = "HTTP Error " + responseCode;

                try {
                    if (conn.getErrorStream() != null) {
                        BufferedReader errorReader = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
                        String errorLine;
                        StringBuilder errorResponse = new StringBuilder();
                        while ((errorLine = errorReader.readLine()) != null) {
                            errorResponse.append(errorLine);
                        }
                        errorReader.close();

                        if (errorResponse.length() > 0) {
                            errorMsg += ": " + errorResponse.toString();
                        }
                    } else {
                        errorMsg += ": No error details from server";
                    }
                } catch (Exception e) {
                    errorMsg += ": Error reading error stream - " + e.getMessage();
                }

                System.out.println(errorMsg);
                JOptionPane.showMessageDialog(null, errorMsg);
            }

            conn.disconnect();
        } catch (Exception e) {
            System.out.println("Error ambilHasil: " + e);
            JOptionPane.showMessageDialog(null, "Error saat ambil hasil: " + e.getMessage());
            e.printStackTrace();
        }
        return null;
    }

    /**
     * Simpan hasil lab dari TERAS ke database lokal
     * Sesuai dengan implementasi PHP
     */
    private boolean simpanHasilLab(String noPermintaan, JsonNode responseData) {
        try {
            System.out.println("=== Mulai simpan hasil lab ===");

            // Parse response data
            JsonNode order = responseData.get("order");
            JsonNode pemeriksaan = responseData.get("pemeriksaan");

            // Ambil data dari order
            String noOrderTeras = order.has("HID") ? order.get("HID").asText() : "";
            String dokterPathologi = order.has("dokter_pathologi") ? order.get("dokter_pathologi").asText() : "";
            String dokterPengirim = order.has("dokter_pengirim") ? order.get("dokter_pengirim").asText() : "";

            // Ambil saran & kesan
            String saran = "";
            String kesan = "";
            if (order.has("catatan")) {
                JsonNode catatan = order.get("catatan");
                saran = catatan.has("analis") ? catatan.get("analis").asText() : "";
                kesan = catatan.has("pk") ? catatan.get("pk").asText() : "";
            }

            // System.out.println("No Order TERAS: " + noOrderTeras);
            // System.out.println("Dokter Pathologi: " + dokterPathologi);
            // System.out.println("Dokter Pengirim: " + dokterPengirim);

            // Ambil data permintaan_lab dari database
            String sqlPermintaan = "SELECT * FROM permintaan_lab WHERE noorder = ?";
            PreparedStatement psPermintaan = koneksi.prepareStatement(sqlPermintaan);
            psPermintaan.setString(1, noPermintaan);
            ResultSet rsPermintaan = psPermintaan.executeQuery();

            if (!rsPermintaan.next()) {
                System.out.println("ERROR: No Order tidak ditemukan di permintaan_lab");
                JOptionPane.showMessageDialog(null, "Data permintaan lab tidak ditemukan");
                rsPermintaan.close();
                psPermintaan.close();
                return false;
            }

            String noRawat = rsPermintaan.getString("no_rawat");
            String tglPermintaan = rsPermintaan.getString("tgl_permintaan");
            String jamPermintaan = rsPermintaan.getString("jam_permintaan");
            String tglHasil = rsPermintaan.getString("tgl_hasil");
            String jamHasil = rsPermintaan.getString("jam_hasil");
            String status = rsPermintaan.getString("status");

            rsPermintaan.close();
            psPermintaan.close();

            // System.out.println("No Rawat: " + noRawat);
            // System.out.println("Tgl Hasil: " + tglHasil + " " + jamHasil);

            // Tanggal & jam saat ini
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd");
            java.text.SimpleDateFormat sdfTime = new java.text.SimpleDateFormat("HH:mm:ss");
            java.util.Date now = new java.util.Date();
            String tgl = sdf.format(now);
            String jam = sdfTime.format(now);

            // Cek apakah sudah ada hasil sebelumnya
            boolean isEdit = (tglHasil != null && !tglHasil.equals("0000-00-00")) &&
                           (jamHasil != null && !jamHasil.equals("00:00:00"));

            if (isEdit) {
                System.out.println("Mode: Edit hasil (sudah ada hasil sebelumnya)");
            } else {
                System.out.println("Mode: Insert hasil baru");
            }

            // Update tgl_hasil dan jam_hasil di permintaan_lab
            String sqlUpdate = "UPDATE permintaan_lab SET tgl_hasil = ?, jam_hasil = ? WHERE noorder = ?";
            PreparedStatement psUpdate = koneksi.prepareStatement(sqlUpdate);
            psUpdate.setString(1, tgl);
            psUpdate.setString(2, jam);
            psUpdate.setString(3, noPermintaan);
            psUpdate.executeUpdate();
            psUpdate.close();

            System.out.println("Update tgl_hasil & jam_hasil: " + tgl + " " + jam);

            // DEBUG: Print struktur pemeriksaan dari TERAS
            System.out.println("=== STRUKTUR PEMERIKSAAN DARI TERAS ===");
            System.out.println("Jumlah keys di pemeriksaan: " + pemeriksaan.size());
            pemeriksaan.fieldNames().forEachRemaining(fieldName -> {
                System.out.println("Key: '" + fieldName + "' (empty=" + fieldName.isEmpty() + ")");
            });
            System.out.println("=== END STRUKTUR ===");

            // Build HashMap dari response TERAS
            // Handle 2 format:
            // 1. Key = id_template (format normal sesuai PHP)
            // 2. Key = empty string (format aneh, match by nama)
            java.util.HashMap<String, JsonNode> hasilMapById = new java.util.HashMap<>();
            java.util.HashMap<String, JsonNode> hasilMapByName = new java.util.HashMap<>();

            pemeriksaan.fields().forEachRemaining(entry -> {
                String key = entry.getKey();
                JsonNode item = entry.getValue();

                if (!key.isEmpty()) {
                    // Format normal: key = id_template
                    hasilMapById.put(key, item);
                    System.out.println("Mapping by ID: key='" + key + "' -> hasil");
                } else {
                    // Format aneh: key = empty, harus match by nama
                    String namaTest = item.has("NmTestInd") ? item.get("NmTestInd").asText().trim().toUpperCase() : "";
                    if (!namaTest.isEmpty()) {
                        hasilMapByName.put(namaTest, item);
                        System.out.println("Mapping by Name: NmTestInd='" + namaTest + "' -> hasil");
                    }
                }
            });

            // Ambil detail permintaan untuk mapping
            String sqlDetail = "SELECT pdpl.*, tl.* " +
                              "FROM permintaan_detail_permintaan_lab pdpl " +
                              "INNER JOIN template_laboratorium tl ON pdpl.id_template = tl.id_template " +
                              "WHERE pdpl.noorder = ?";
            PreparedStatement psDetail = koneksi.prepareStatement(sqlDetail);
            psDetail.setString(1, noPermintaan);
            ResultSet rsDetail = psDetail.executeQuery();

            int jumlahSimpan = 0;
            while (rsDetail.next()) {
                String idTemplate = rsDetail.getString("id_template");
                String namaPemeriksaan = rsDetail.getString("Pemeriksaan").trim().toUpperCase();
                System.out.println("Mencari hasil untuk id_template: " + idTemplate + ", nama: '" + namaPemeriksaan + "'");

                JsonNode hasilItem = null;

                // Prioritas 1: Match by ID (seperti PHP)
                if (hasilMapById.containsKey(idTemplate)) {
                    System.out.println("FOUND by ID! id_template: " + idTemplate);
                    hasilItem = hasilMapById.get(idTemplate);
                }
                // Prioritas 2: Match by Name (fallback)
                else if (hasilMapByName.containsKey(namaPemeriksaan)) {
                    System.out.println("FOUND by Name! pemeriksaan: " + namaPemeriksaan);
                    hasilItem = hasilMapByName.get(namaPemeriksaan);
                }

                if (hasilItem != null) {

                    String hasil = hasilItem.has("hasil") ? hasilItem.get("hasil").asText() : "";
                    String nilnor = hasilItem.has("nilnor") ? hasilItem.get("nilnor").asText().replace("&lt;", "<") : "";
                    String keterangan = hasilItem.has("has_ket") ? hasilItem.get("has_ket").asText() : "";
                    String nipPetugas = hasilItem.has("hasil_oleh") ? hasilItem.get("hasil_oleh").asText() : "";

                    String kdJenisPrw = rsDetail.getString("kd_jenis_prw");
                    String bagianRs = rsDetail.getString("bagian_rs");
                    String bhp = rsDetail.getString("bhp");
                    String bagianPerujuk = rsDetail.getString("bagian_perujuk");
                    String bagianDokter = rsDetail.getString("bagian_dokter");
                    String bagianLaborat = rsDetail.getString("bagian_laborat");
                    String biayaItem = rsDetail.getString("biaya_item");

                    if (isEdit) {
                        // UPDATE detail_periksa_lab
                        String sqlUpdateDetail = "UPDATE detail_periksa_lab SET nilai = ?, nilai_rujukan = ?, keterangan = ? " +
                                                "WHERE no_rawat = ? AND id_template = ? AND tgl_periksa = ? AND jam = ?";
                        PreparedStatement psUpdateDetail = koneksi.prepareStatement(sqlUpdateDetail);
                        psUpdateDetail.setString(1, hasil);
                        psUpdateDetail.setString(2, nilnor);
                        psUpdateDetail.setString(3, keterangan);
                        psUpdateDetail.setString(4, noRawat);
                        psUpdateDetail.setString(5, idTemplate);
                        psUpdateDetail.setString(6, tgl);
                        psUpdateDetail.setString(7, jam);
                        int updated = psUpdateDetail.executeUpdate();
                        psUpdateDetail.close();

                        if (updated > 0) {
                            jumlahSimpan++;
                            System.out.println("Update detail_periksa_lab untuk id_template: " + idTemplate);
                        }
                    } else {
                        // INSERT detail_periksa_lab
                        String sqlInsertDetail = "INSERT IGNORE INTO detail_periksa_lab " +
                                                "(no_rawat, kd_jenis_prw, tgl_periksa, jam, id_template, nilai, nilai_rujukan, keterangan, " +
                                                "bagian_rs, bhp, bagian_perujuk, bagian_dokter, bagian_laborat, biaya_item) " +
                                                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
                        PreparedStatement psInsertDetail = koneksi.prepareStatement(sqlInsertDetail);
                        psInsertDetail.setString(1, noRawat);
                        psInsertDetail.setString(2, kdJenisPrw);
                        psInsertDetail.setString(3, tgl);
                        psInsertDetail.setString(4, jam);
                        psInsertDetail.setString(5, idTemplate);
                        psInsertDetail.setString(6, hasil);
                        psInsertDetail.setString(7, nilnor);
                        psInsertDetail.setString(8, keterangan);
                        psInsertDetail.setString(9, bagianRs);
                        psInsertDetail.setString(10, bhp);
                        psInsertDetail.setString(11, bagianPerujuk);
                        psInsertDetail.setString(12, bagianDokter);
                        psInsertDetail.setString(13, bagianLaborat);
                        psInsertDetail.setString(14, biayaItem);
                        psInsertDetail.executeUpdate();
                        psInsertDetail.close();

                        jumlahSimpan++;
                        System.out.println("Insert detail_periksa_lab untuk id_template: " + idTemplate);
                    }
                } else {
                    System.out.println("WARNING: Tidak ada hasil di TERAS untuk pemeriksaan: '" + namaPemeriksaan + "' (id_template: " + idTemplate + ")");
                }
            }
            rsDetail.close();
            psDetail.close();

            System.out.println("Jumlah detail tersimpan: " + jumlahSimpan);

            // Insert periksa_lab (hanya jika mode insert, bukan edit)
            System.out.println("=== CEK INSERT PERIKSA_LAB ===");
            System.out.println("isEdit: " + isEdit);
            System.out.println("tglHasil: " + tglHasil);
            System.out.println("jamHasil: " + jamHasil);

            if (!isEdit) {
                System.out.println("Masuk ke blok insert periksa_lab");

                // Cek apakah detail_periksa_lab sudah ada (sesuai logika PHP)
                // PENTING: PHP cek dengan tgl_permintaan & jam_permintaan, BUKAN tgl & jam yang baru!
                String sqlCekDetail = "SELECT * FROM detail_periksa_lab WHERE no_rawat = ? AND tgl_periksa = ? AND jam = ?";
                PreparedStatement psCekDetail = koneksi.prepareStatement(sqlCekDetail);
                psCekDetail.setString(1, noRawat);
                psCekDetail.setString(2, tgl);  // Menggunakan tgl hari ini
                psCekDetail.setString(3, jam);  // Menggunakan jam sekarang
                ResultSet rsCekDetail = psCekDetail.executeQuery();

                boolean adaDetail = rsCekDetail.next();
                rsCekDetail.close();
                psCekDetail.close();

                System.out.println("Ada detail_periksa_lab dengan tgl=" + tgl + " jam=" + jam + ": " + adaDetail);
                System.out.println("(Note: tgl_permintaan=" + tglPermintaan + " jam_permintaan=" + jamPermintaan + ")");

                if (adaDetail) {
                    // Ambil data jenis perawatan lab
                    String sqlJenisPrw = "SELECT pdpl.*, jpl.* " +
                                        "FROM permintaan_detail_permintaan_lab pdpl " +
                                        "INNER JOIN jns_perawatan_lab jpl ON pdpl.kd_jenis_prw = jpl.kd_jenis_prw " +
                                        "WHERE pdpl.noorder = ?";
                    PreparedStatement psJenisPrw = koneksi.prepareStatement(sqlJenisPrw);
                    psJenisPrw.setString(1, noPermintaan);
                    ResultSet rsJenisPrw = psJenisPrw.executeQuery();

                    int statusRawat = status.equalsIgnoreCase("ralan") ? 1 : 2;
                    int jumlahPeriksa = 0;

                    while (rsJenisPrw.next()) {
                        String kdJenisPrw = rsJenisPrw.getString("kd_jenis_prw");
                        String bagianRs = rsJenisPrw.getString("bagian_rs");
                        String bhp = rsJenisPrw.getString("bhp");
                        String tarifPerujuk = rsJenisPrw.getString("tarif_perujuk");
                        String tarifDokter = rsJenisPrw.getString("tarif_tindakan_dokter");
                        String tarifPetugas = rsJenisPrw.getString("tarif_tindakan_petugas");
                        String kso = rsJenisPrw.getString("kso");
                        String menejemen = rsJenisPrw.getString("menejemen");
                        String totalByr = rsJenisPrw.getString("total_byr");
                        String kategori = rsJenisPrw.getString("kategori");

                        // Ambil nip dari user yang login
                        String nipPetugas = akses.getkode();

                        System.out.println("Akan insert periksa_lab dengan:");
                        System.out.println("  no_rawat: " + noRawat);
                        System.out.println("  kd_jenis_prw: " + kdJenisPrw);
                        System.out.println("  nip: " + nipPetugas);
                        System.out.println("  dokter_perujuk: " + dokterPengirim);
                        System.out.println("  kd_dokter: " + dokterPathologi);

                        String sqlInsertPeriksa = "INSERT IGNORE INTO periksa_lab " +
                                                "(no_rawat, nip, kd_jenis_prw, tgl_periksa, jam, dokter_perujuk, bagian_rs, bhp, " +
                                                "tarif_perujuk, tarif_tindakan_dokter, tarif_tindakan_petugas, kso, menejemen, biaya, " +
                                                "kd_dokter, status, kategori) " +
                                                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
                        PreparedStatement psInsertPeriksa = koneksi.prepareStatement(sqlInsertPeriksa);
                        psInsertPeriksa.setString(1, noRawat);
                        psInsertPeriksa.setString(2, nipPetugas);
                        psInsertPeriksa.setString(3, kdJenisPrw);
                        psInsertPeriksa.setString(4, tgl);
                        psInsertPeriksa.setString(5, jam);
                        psInsertPeriksa.setString(6, dokterPengirim);
                        psInsertPeriksa.setString(7, bagianRs);
                        psInsertPeriksa.setString(8, bhp);
                        psInsertPeriksa.setString(9, tarifPerujuk);
                        psInsertPeriksa.setString(10, tarifDokter);
                        psInsertPeriksa.setString(11, tarifPetugas);
                        psInsertPeriksa.setString(12, kso);
                        psInsertPeriksa.setString(13, menejemen);
                        psInsertPeriksa.setString(14, totalByr);
                        psInsertPeriksa.setString(15, dokterPathologi);
                        psInsertPeriksa.setInt(16, statusRawat);
                        psInsertPeriksa.setString(17, kategori);

                        int rowsInserted = psInsertPeriksa.executeUpdate();
                        psInsertPeriksa.close();

                        if (rowsInserted > 0) {
                            jumlahPeriksa++;
                            System.out.println("✓ Berhasil insert periksa_lab untuk kd_jenis_prw: " + kdJenisPrw);
                        } else {
                            System.out.println("✗ INSERT IGNORE skip (data sudah ada) untuk kd_jenis_prw: " + kdJenisPrw);
                        }
                    }

                    rsJenisPrw.close();
                    psJenisPrw.close();

                    System.out.println("Total periksa_lab berhasil diinsert: " + jumlahPeriksa);
                } else {
                    System.out.println("SKIP insert periksa_lab karena detail_periksa_lab belum ada");
                }
            } else {
                System.out.println("SKIP insert periksa_lab karena mode EDIT (tgl_hasil sudah ada)");
            }

            // Simpan saran & kesan
            if (!saran.isEmpty() || !kesan.isEmpty()) {
                // Cek apakah sudah ada
                String sqlCekSaran = "SELECT * FROM saran_kesan_lab WHERE no_rawat = ? AND tgl_periksa = ? AND jam = ?";
                PreparedStatement psCekSaran = koneksi.prepareStatement(sqlCekSaran);
                psCekSaran.setString(1, noRawat);
                psCekSaran.setString(2, tgl);
                psCekSaran.setString(3, jam);
                ResultSet rsCekSaran = psCekSaran.executeQuery();

                if (rsCekSaran.next()) {
                    // UPDATE
                    String sqlUpdateSaran = "UPDATE saran_kesan_lab SET saran = ?, kesan = ? " +
                                           "WHERE no_rawat = ? AND tgl_periksa = ? AND jam = ?";
                    PreparedStatement psUpdateSaran = koneksi.prepareStatement(sqlUpdateSaran);
                    psUpdateSaran.setString(1, saran);
                    psUpdateSaran.setString(2, kesan);
                    psUpdateSaran.setString(3, noRawat);
                    psUpdateSaran.setString(4, tgl);
                    psUpdateSaran.setString(5, jam);
                    psUpdateSaran.executeUpdate();
                    psUpdateSaran.close();

                    System.out.println("Update saran & kesan");
                } else {
                    // INSERT
                    String sqlInsertSaran = "INSERT INTO saran_kesan_lab (no_rawat, tgl_periksa, jam, saran, kesan) " +
                                           "VALUES (?, ?, ?, ?, ?)";
                    PreparedStatement psInsertSaran = koneksi.prepareStatement(sqlInsertSaran);
                    psInsertSaran.setString(1, noRawat);
                    psInsertSaran.setString(2, tgl);
                    psInsertSaran.setString(3, jam);
                    psInsertSaran.setString(4, saran);
                    psInsertSaran.setString(5, kesan);
                    psInsertSaran.executeUpdate();
                    psInsertSaran.close();

                    System.out.println("Insert saran & kesan");
                }

                rsCekSaran.close();
                psCekSaran.close();
            }

            System.out.println("=== Selesai simpan hasil lab ===");
            return true;

        } catch (Exception e) {
            System.out.println("Error simpanHasilLab: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }
}
