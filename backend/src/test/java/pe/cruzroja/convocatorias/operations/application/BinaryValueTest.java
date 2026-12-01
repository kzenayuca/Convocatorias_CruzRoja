package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BinaryValueTest {
    @Test
    void evidenceComparesContentAndMediaType() {
        var first = new EvidenceFile(new byte[] {1, 2}, "image/png");
        var same = new EvidenceFile(new byte[] {1, 2}, "image/png");
        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertEquals(first.toString(), same.toString());
        assertNotEquals(first, new EvidenceFile(new byte[] {2, 1}, "image/png"));
        assertNotEquals(first, new EvidenceFile(new byte[] {1, 2}, "image/jpeg"));
        assertNotEquals(first, null);
        assertNotEquals(first, "other");
    }

    @Test
    void photosCompareContentAndMediaType() {
        var first = new CalloutRepository.TeamPhoto(new byte[] {1, 2}, "image/png");
        var same = new CalloutRepository.TeamPhoto(new byte[] {1, 2}, "image/png");
        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertEquals(first.toString(), same.toString());
        assertNotEquals(first, new CalloutRepository.TeamPhoto(new byte[] {2, 1}, "image/png"));
        assertNotEquals(first, new CalloutRepository.TeamPhoto(new byte[] {1, 2}, "image/jpeg"));
        assertNotEquals(first, null);
    }

    @Test
    void externalMutationDoesNotChangeEqualityOrHashCode() {
        byte[] source = {1, 2};
        var evidence = new EvidenceFile(source, "image/png");
        var photo = new CalloutRepository.TeamPhoto(source, "image/png");
        int evidenceHash = evidence.hashCode();
        int photoHash = photo.hashCode();
        source[0] = 9;
        evidence.bytes()[0] = 8;
        photo.bytes()[0] = 7;
        assertArrayEquals(new byte[] {1, 2}, evidence.bytes());
        assertArrayEquals(new byte[] {1, 2}, photo.bytes());
        assertEquals(evidenceHash, evidence.hashCode());
        assertEquals(photoHash, photo.hashCode());
    }
}
