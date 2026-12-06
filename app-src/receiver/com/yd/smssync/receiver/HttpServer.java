package com.yd.smssync.receiver;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

/** 手写极简 HTTP/1.1 服务端，不引第三方库。 */
public class HttpServer {

    public interface Handler {
        /** 返回 JSON 字符串 */
        String handle(String method, String path, String query, String body) throws Exception;
    }

    private final int port;
    private final Handler handler;
    private ServerSocket ss;
    private volatile boolean running;

    public HttpServer(int port, Handler handler) {
        this.port = port;
        this.handler = handler;
    }

    public void start() throws IOException {
        ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(port));
        running = true;
        Thread t = new Thread(this::acceptLoop, "http-accept");
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        try {
            if (ss != null) ss.close();
        } catch (Exception ignored) { }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket s = ss.accept();
                Thread t = new Thread(() -> handle(s), "http-conn");
                t.setDaemon(true);
                t.start();
            } catch (Exception e) {
                if (running) {
                    try { Thread.sleep(200); } catch (InterruptedException ignored) { }
                }
            }
        }
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(10000);
            InputStream in = s.getInputStream();

            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int nl = 0, b;
            while ((b = in.read()) != -1) {
                head.write(b);
                if (b == '\n') {
                    nl++;
                    if (nl >= 2) break;
                } else if (b != '\r') {
                    nl = 0;
                }
                if (head.size() > 16384) break;
            }

            String hs = head.toString("UTF-8");
            if (hs.isEmpty()) { s.close(); return; }
            String[] lines = hs.split("\r?\n");
            String[] first = lines[0].split(" ");
            if (first.length < 2) { s.close(); return; }

            String method = first[0];
            String target = first[1];
            int contentLength = 0;
            for (String line : lines) {
                int i = line.indexOf(':');
                if (i > 0 && line.substring(0, i).trim().equalsIgnoreCase("Content-Length")) {
                    try { contentLength = Integer.parseInt(line.substring(i + 1).trim()); } catch (Exception ignored) { }
                }
            }

            String body = "";
            if (contentLength > 0 && contentLength < 1024 * 512) {
                byte[] data = new byte[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int n = in.read(data, read, contentLength - read);
                    if (n <= 0) break;
                    read += n;
                }
                body = new String(data, 0, read, "UTF-8");
            }

            String path = target;
            String query = "";
            int q = target.indexOf('?');
            if (q >= 0) {
                path = target.substring(0, q);
                query = target.substring(q + 1);
            }

            String resp;
            try {
                resp = handler.handle(method, path, query, body);
                if (resp == null) resp = "{\"ok\":false,\"err\":\"empty\"}";
            } catch (Throwable t) {
                resp = "{\"ok\":false,\"err\":\"" + com.yd.smssync.common.Json.esc(String.valueOf(t)) + "\"}";
            }
            write(s, resp);
        } catch (Throwable ignored) {
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
    }

    private void write(Socket s, String body) throws IOException {
        byte[] data = body.getBytes("UTF-8");
        OutputStream out = s.getOutputStream();
        String header = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: application/json; charset=utf-8\r\n"
                + "Content-Length: " + data.length + "\r\n"
                + "Connection: close\r\n"
                + "\r\n";
        out.write(header.getBytes("UTF-8"));
        out.write(data);
        out.flush();
    }
}