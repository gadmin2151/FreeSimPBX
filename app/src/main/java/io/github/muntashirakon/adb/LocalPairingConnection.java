// SPDX-License-Identifier: GPL-3.0-or-later OR Apache-2.0
// Adapted from libadb-android 3.1.1 PairingConnectionCtx.java, © Muntashir Al-Islam.

package io.github.muntashirakon.adb;

import android.net.ssl.SSLSockets;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;

import javax.net.ssl.SSLSocket;

/** Runs the upstream pairing exchange with a caller-owned, cancellable loopback socket. */
public final class LocalPairingConnection {
    private static final String LOOPBACK = "127.0.0.1";
    private static final int CONNECT_TIMEOUT_MS = 4_000;
    private static final int READ_TIMEOUT_MS = 6_000;
    private static final int VERSION = 1;
    private static final int SPAKE2_MESSAGE = 0;
    private static final int PEER_INFO = 1;
    private static final int PEER_INFO_SIZE = 8_192;
    private static final int MAX_PAYLOAD = 2 * PEER_INFO_SIZE;

    private LocalPairingConnection() {}

    public static void pair(Socket socket, int port, byte[] code, KeyStore.PrivateKeyEntry identity, String name)
            throws IOException, GeneralSecurityException {
        KeyPair keys = new KeyPair(identity.getPrivateKey(), identity.getCertificate());
        byte[] publicKey = AndroidPubkey.encodeWithName((RSAPublicKey) keys.getPublicKey(), name);
        socket.connect(new InetSocketAddress(LOOPBACK, port), CONNECT_TIMEOUT_MS);
        socket.setSoTimeout(READ_TIMEOUT_MS);
        try (SSLSocket tls = (SSLSocket) SslUtils.getSslContext(keys).getSocketFactory()
                .createSocket(socket, LOOPBACK, port, true)) {
            tls.startHandshake();
            byte[] material = SSLSockets.exportKeyingMaterial(tls, "adb-label\u0000", null, 64);
            if (material == null) throw new IOException("Wireless debugging TLS handshake is incomplete");
            byte[] password = Arrays.copyOf(code, code.length + material.length);
            System.arraycopy(material, 0, password, code.length, material.length);
            Arrays.fill(material, (byte) 0);
            PairingAuthCtx pairing;
            try {
                pairing = PairingAuthCtx.createAlice(password);
            } finally {
                Arrays.fill(password, (byte) 0);
            }
            if (pairing == null) throw new IOException("Could not initialize wireless debugging pairing");
            try {
                exchange(tls, pairing, publicKey);
            } finally {
                pairing.destroy();
            }
        }
    }

    private static void exchange(SSLSocket tls, PairingAuthCtx pairing, byte[] publicKey) throws IOException {
        DataOutputStream out = new DataOutputStream(tls.getOutputStream());
        DataInputStream in = new DataInputStream(tls.getInputStream());
        write(out, SPAKE2_MESSAGE, pairing.getMsg());
        if (!pairing.initCipher(read(in, SPAKE2_MESSAGE))) {
            throw new IOException("Wireless debugging pairing exchange failed");
        }

        byte[] peerInfo = new byte[PEER_INFO_SIZE];
        // The first byte is the ADB public-key peer type (0); the rest is NUL-padded.
        System.arraycopy(publicKey, 0, peerInfo, 1, publicKey.length);
        write(out, PEER_INFO, pairing.encrypt(peerInfo));
        byte[] reply = pairing.decrypt(read(in, PEER_INFO));
        if (reply == null || reply.length != PEER_INFO_SIZE || reply[0] != 1) {
            throw new IOException("The wireless debugging code was rejected");
        }
    }

    private static void write(DataOutputStream out, int type, byte[] body) throws IOException {
        if (body == null) throw new IOException("Could not encode wireless debugging pairing message");
        out.writeByte(VERSION);
        out.writeByte(type);
        out.writeInt(body.length);
        out.write(body);
        out.flush();
    }

    private static byte[] read(DataInputStream in, int type) throws IOException {
        int version = in.readUnsignedByte();
        int actualType = in.readUnsignedByte();
        int size = in.readInt();
        if (version != VERSION || actualType != type || size < 1 || size > MAX_PAYLOAD) {
            throw new IOException("Invalid wireless debugging pairing response");
        }
        byte[] body = new byte[size];
        in.readFully(body);
        return body;
    }
}
