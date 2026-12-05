package pe.cruzroja.convocatorias.operations.web;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

class JustificationsControllerTest {
    @Test
    void missingEvidenceIsDistinctFromAnUploadedEmptyFile() throws Exception {
        assertTrue(JustificationsController.bytes(null).isEmpty());
        var empty = new MockMultipartFile("file", new byte[0]);
        assertArrayEquals(new byte[0], JustificationsController.bytes(empty).orElseThrow());
    }

    @Test
    void uploadedEvidenceRetainsItsContents() throws Exception {
        byte[] contents = {1, 2, 3};
        var file = new MockMultipartFile("file", contents);
        assertArrayEquals(contents, JustificationsController.bytes(file).orElseThrow());
    }

    @Test
    void oversizedEvidenceIsRejectedBeforeReadingItsContents() throws Exception {
        var file = mock(MultipartFile.class);
        when(file.getSize()).thenReturn(10L * 1024 * 1024 + 1);
        assertThrows(
                MaxUploadSizeExceededException.class, () -> JustificationsController.bytes(file));
        verify(file, never()).getBytes();
    }
}
