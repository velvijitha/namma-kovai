package com.nammakovai.storage;

import static com.nammakovai.support.TestBrowser.body;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestBrowser;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Uploading photos: normal ones, strange ones and dangerous ones. */
@IntegrationTest
class ImageUploadTests {

    private static final String SECRET = "GPS-of-my-home";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestBrowser browser;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private StorageProperties storage;

    private TestAdmin.CreatedPlace place;

    @BeforeEach
    void publishAPlace() {
        place = admin.publishedDestination();
    }

    @Test
    void visitorsSeeTheShrunkenPhotoWithItsCredit() throws IOException {
        MvcTestResult upload = upload("../../evil.sh", picture("jpg", 2000, 1000));

        assertThat(upload).hasStatus(201).bodyJson().extractingPath("$.cover").isEqualTo(true);
        String url = JsonPath.read(body(upload), "$.url");
        assertThat(url).matches("/media/[0-9a-f-]{36}\\.jpg"); // our own name, never the one from the user

        BufferedImage full = download(url);
        assertThat(List.of(full.getWidth(), full.getHeight())).containsExactly(1600, 800);
        BufferedImage small = download(JsonPath.read(body(upload), "$.thumbnailUrl"));
        assertThat(List.of(small.getWidth(), small.getHeight())).containsExactly(480, 240);

        MvcTestResult page = browser.get("/api/v1/places/" + place.slug(), null);
        assertThat(page).bodyJson().extractingPath("$.images[0].credit").isEqualTo("Test Photographer");
        assertThat(page).bodyJson().extractingPath("$.images[0].license").isEqualTo("Own photo");
    }

    @Test
    void phonePhotosLoseTheirLocationAndStandUpright() throws IOException {
        byte[] phonePhoto = withExif(picture("jpg", 300, 200));
        assertThat(new String(phonePhoto, StandardCharsets.ISO_8859_1)).contains(SECRET);

        String url = JsonPath.read(body(upload("phone.jpg", phonePhoto)), "$.url");

        byte[] stored = mvc.get().uri(url).exchange().getResponse().getContentAsByteArray();
        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain(SECRET).doesNotContain("Exif");
        BufferedImage picture = download(url);
        assertThat(List.of(picture.getWidth(), picture.getHeight())).as("turned by 90 degrees")
                .containsExactly(200, 300);
    }

    @Test
    void transparentPartsBecomeWhite() throws IOException {
        BufferedImage transparent = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);

        BufferedImage stored = download(JsonPath.read(body(upload("a.png", encode(transparent, "png"))), "$.url"));

        assertThat(new Color(stored.getRGB(10, 10))).isEqualTo(Color.WHITE);
    }

    @Test
    void refusesFilesThatAreNoPhotos() throws IOException {
        long filesBefore = storedFiles();
        byte[] jpeg = picture("jpg", 300, 200);

        expectProblemWith("file", upload("text.jpg", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)));
        expectProblemWith("file", upload("empty.jpg", new byte[0]));
        expectProblemWith("file", upload("moving.gif", picture("gif", 20, 20)));
        expectProblemWith("file", upload("header-only.jpg", Arrays.copyOf(jpeg, 200)));
        // A few bytes that claim to be 50,000 x 50,000 pixels: "decompression bomb".
        MvcTestResult bomb = upload("bomb.png", pngHeader(50_000, 50_000));
        expectProblemWith("file", bomb);
        assertThat(bomb).bodyJson().extractingPath("$.errors[0].message").asString().contains("megapixels");

        assertThat(storedFiles()).as("nothing is left behind").isEqualTo(filesBefore);
    }

    @Test
    void everyPhotoNeedsCreditLicenceAndDescription() throws IOException {
        MvcTestResult result = mvc.post().uri("/api/v1/admin/places/" + place.id() + "/images")
                .header("Authorization", "Bearer " + admin.token())
                .multipart().file(new MockMultipartFile("file", picture("jpg", 20, 20))).exchange();

        assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder("altText", "credit", "license");
    }

    @Test
    void adminsSeeThePhotosOfAHiddenPlaceToo() throws IOException {
        int photo = upload();
        assertThat(admin.post("/places/" + place.id() + "/archive", null)).hasStatusOk();

        assertThat(admin.get("/places/" + place.id() + "/images")).hasStatusOk()
                .bodyJson().extractingPath("$[*].id").asArray().containsExactly(photo);
        assertThat(admin.get("/places/999999/images")).hasStatus(404);
    }

    @Test
    void thereIsAlwaysExactlyOneCover() throws IOException {
        int first = upload();
        int second = upload();
        int third = upload();
        expectCover(first);

        assertThat(admin.post("/images/" + third + "/cover", null)).hasStatusOk();
        expectCover(third);
        assertThat(admin.delete("/images/" + third)).hasStatus(204);
        expectCover(first);
        assertThat(admin.delete("/images/" + second)).hasStatus(204);
        expectCover(first);

        assertThat(admin.auditRows("PLACE_IMAGE", third)).as("upload, cover, delete").isEqualTo(3);
    }

    @Test
    void deletingAPhotoDeletesItsFiles() throws IOException {
        long before = storedFiles();
        MvcTestResult upload = upload("a.jpg", picture("jpg", 20, 20));
        assertThat(storedFiles()).isEqualTo(before + 2);

        int id = JsonPath.read(body(upload), "$.id");
        assertThat(admin.delete("/images/" + id)).hasStatus(204);
        assertThat(storedFiles()).isEqualTo(before);
        assertThat(mvc.get().uri(JsonPath.<String>read(body(upload), "$.url"))).hasStatus(404);
        assertThat(admin.delete("/images/" + id)).hasStatus(404);
    }

    @Test
    void detailsOfAPhotoCanBeCorrected() throws IOException {
        int id = upload();

        assertThat(admin.put("/images/" + id, """
                {"altText": "A better description", "credit": "Someone", "license": "CC BY-SA 4.0",
                 "sourceUrl": "https://commons.wikimedia.org/wiki/Example", "sortOrder": 5}""")).hasStatusOk()
                .bodyJson().extractingPath("$.license").isEqualTo("CC BY-SA 4.0");
        assertThat(admin.auditRows("PLACE_IMAGE", id)).isEqualTo(2);
    }

    @Test
    void aPlaceHasAtMostTwentyPhotos() throws IOException {
        byte[] tiny = picture("jpg", 2, 2);
        for (int i = 0; i < 20; i++) {
            assertThat(upload("a.jpg", tiny)).hasStatus(201);
        }
        long before = storedFiles();

        assertThat(upload("a.jpg", tiny)).hasStatus(409);
        assertThat(storedFiles()).as("the refused file is removed again").isEqualTo(before);
    }

    @Test
    void theMediaFolderDoesNotOpenOtherFiles() {
        for (String uri : List.of("/media/", "/media/missing.jpg", "/media/../pom.xml",
                "/media/%2e%2e/%2e%2e/pom.xml", "/media/..%2f..%2fpom.xml", "/media/..%5c..%5cpom.xml")) {
            int status = mvc.get().uri(java.net.URI.create(uri)).exchange().getResponse().getStatus();
            assertThat(status).as(uri).isGreaterThanOrEqualTo(400).isLessThan(500);
        }
    }

    // ---- Helpers -----------------------------------------------------------

    private int upload() throws IOException {
        return JsonPath.read(body(upload("a.jpg", picture("jpg", 20, 20))), "$.id");
    }

    private MvcTestResult upload(String fileName, byte[] content) {
        return mvc.post().uri("/api/v1/admin/places/" + place.id() + "/images")
                .header("Authorization", "Bearer " + admin.token())
                .multipart().file(new MockMultipartFile("file", fileName, "image/jpeg", content))
                .param("altText", "A test picture").param("credit", "Test Photographer").param("license", "Own photo")
                .exchange();
    }

    private void expectCover(int imageId) {
        assertThat(browser.get("/api/v1/places/" + place.slug(), null)).bodyJson()
                .extractingPath("$.images[?(@.cover == true)].id").asArray().containsExactly(imageId);
    }

    private static void expectProblemWith(String field, MvcTestResult result) {
        assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly(field);
    }

    private BufferedImage download(String url) throws IOException {
        MvcTestResult result = mvc.get().uri(url).exchange();
        assertThat(result).hasStatusOk().hasContentType("image/jpeg");
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("max-age=31536000", "immutable");
        return ImageIO.read(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()));
    }

    private long storedFiles() throws IOException {
        try (var files = java.nio.file.Files.list(storage.directory())) {
            return files.count();
        }
    }

    private static byte[] picture(String format, int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D canvas = image.createGraphics();
        canvas.setColor(Color.ORANGE);
        canvas.fillRect(0, 0, width, height);
        canvas.dispose();
        return encode(image, format);
    }

    private static byte[] encode(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, output)).isTrue();
        return output.toByteArray();
    }

    /** Adds what a phone camera adds: a private note, and "turn this picture by 90 degrees". */
    private static byte[] withExif(byte[] jpeg) throws IOException {
        byte[] note = (SECRET + "\0").getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream exif = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(exif);
        out.writeBytes("Exif\0\0MM");
        out.writeShort(42);
        out.writeInt(8);              // the list of fields starts at byte 8
        out.writeShort(2);            // two fields:
        writeField(out, 0x010E, 2, note.length, 38); // a text, stored at byte 38
        writeField(out, 0x0112, 3, 1, 6 << 16);      // orientation 6
        out.writeInt(0);
        out.write(note);

        ByteArrayOutputStream result = new ByteArrayOutputStream();
        DataOutputStream photo = new DataOutputStream(result);
        photo.write(jpeg, 0, 2);      // start of image
        photo.writeShort(0xFFE1);     // EXIF block
        photo.writeShort(exif.size() + 2);
        photo.write(exif.toByteArray());
        photo.write(jpeg, 2, jpeg.length - 2);
        return result.toByteArray();
    }

    private static void writeField(DataOutputStream out, int tag, int type, int count, int value) throws IOException {
        out.writeShort(tag);
        out.writeShort(type);
        out.writeInt(count);
        out.writeInt(value);
    }

    private static byte[] pngHeader(int width, int height) throws IOException {
        ByteArrayOutputStream chunk = new ByteArrayOutputStream();
        DataOutputStream header = new DataOutputStream(chunk);
        header.writeBytes("IHDR");
        header.writeInt(width);
        header.writeInt(height);
        header.write(new byte[] {8, 2, 0, 0, 0});
        CRC32 checksum = new CRC32();
        checksum.update(chunk.toByteArray());

        ByteArrayOutputStream png = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(png);
        out.writeLong(0x89504E470D0A1A0AL);
        out.writeInt(13);
        out.write(chunk.toByteArray());
        out.writeInt((int) checksum.getValue());
        return png.toByteArray();
    }
}
