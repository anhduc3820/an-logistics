package vn.anlogistics.tms.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UserSessionStoreTest {

    /** TC-509-U1: véc-tơ chuẩn của FIPS 180-2, chữ thường như PostgreSQL trả ra. */
    @Test
    void sessionIdIsHashedWithSha256() {
        assertThat(UserSessionStore.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
