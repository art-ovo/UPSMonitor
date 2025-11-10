package com.art.upsmonitor;

import java.io.*;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.HashMap;
import java.util.Map;

/**
 * UPS监控核心类
 * 负责与NUT服务器通信，获取UPS数据
 */
public class UPSMonitor {

    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final String upsName;

    private Socket socket;
    private BufferedReader reader;
    private BufferedWriter writer;

    /**
     * 构造函数
     */
    public UPSMonitor(String host, int port, String username, String password, String upsName) {
        this.host = host;
        this.port = port;
        this.username = username;
        this.password = password;
        this.upsName = upsName;
    }

    /**
     * 连接到UPS服务器
     */
    public void connect() throws IOException {
        socket = new Socket(host, port);
        socket.setSoTimeout(5000); // 5秒超时

        reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));

        // 登录认证
        sendCommand("USERNAME " + username);
        sendCommand("PASSWORD " + password);
    }

    /**
     * 断开连接
     */
    public void disconnect() throws IOException {
        if (socket != null && !socket.isClosed()) {
            try {
                sendCommand("LOGOUT");
            } catch (Exception e) {
                // 忽略登出错误
            }
            socket.close();
        }
    }

    /**
     * 获取UPS数据
     */
    public Map<String, String> getUPSData() throws IOException {
        String response = sendCommand("LIST VAR " + upsName);
        return parseUPSData(response);
    }

    /**
     * 发送命令并接收响应
     */
    private String sendCommand(String command) throws IOException {
        if (socket == null || socket.isClosed()) {
            throw new IOException("连接未建立");
        }

        // 发送命令
        writer.write(command + "\n");
        writer.flush();

        // 接收响应
        return receiveAll();
    }

    /**
     * 接收所有数据
     */
    private String receiveAll() throws IOException {
        StringBuilder buffer = new StringBuilder();
        String line;

        try {
            while ((line = reader.readLine()) != null) {
                buffer.append(line).append("\n");

                // 检查是否收到结束标记
                if (line.contains("END LIST VAR") || line.equals("OK")) {
                    break;
                }

                // 如果是简单的OK响应，也直接返回
                if (line.startsWith("OK") && buffer.length() < 10) {
                    break;
                }
            }
        } catch (SocketTimeoutException e) {
            // 超时也返回已接收的数据
            if (buffer.length() == 0) {
                throw new IOException("读取超时，未收到数据");
            }
        }

        return buffer.toString();
    }

    /**
     * 解析UPS数据
     */
    private Map<String, String> parseUPSData(String response) {
        Map<String, String> data = new HashMap<>();

        String[] lines = response.split("\n");
        for (String line : lines) {
            line = line.trim();

            // 解析格式: VAR ups0 battery.charge "100"
            if (line.startsWith("VAR " + upsName)) {
                String[] parts = line.split("\\s+", 4);
                if (parts.length >= 4) {
                    String key = parts[2];
                    String value = parts[3].replaceAll("^\"|\"$", ""); // 移除引号
                    data.put(key, value);
                }
            }
        }

        return data;
    }

    /**
     * 检查连接状态
     */
    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }
}
