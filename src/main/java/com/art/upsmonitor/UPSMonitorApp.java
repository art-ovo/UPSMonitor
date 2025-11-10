package com.art.upsmonitor;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import javafx.animation.Timeline;
import javafx.animation.KeyFrame;
import javafx.util.Duration;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * UPS实时监控应用程序 - 可爱优化版
 * 支持多种自动关机模式和萌系界面
 */
public class UPSMonitorApp extends Application {

    // 配置参数
    private static final String HOST = "192.168.6.25";
    private static final int PORT = 3493;
    private static final String USERNAME = "nut";
    private static final String PASSWORD = "nut";
    private static final String UPS_NAME = "ups0";
    private static final int REFRESH_INTERVAL = 5;

    // UI组件
    private Label statusLabel;
    private Label timeLabel;
    private FlowPane priorityDataFlow;
    private ScrollPane otherDataPane;
    private FlowPane otherDataFlow;
    private Button startButton;
    private Button stopButton;
    private TextField hostField;
    private TextField portField;
    private TextField upsNameField;
    private Spinner<Integer> refreshSpinner;

    // 自动关机
    private CheckBox autoShutdownCheckBox;
    private ComboBox<String> shutdownModeCombo;
    private Spinner<Integer> shutdownTimeSpinner;
    private Spinner<Integer> batteryLevelSpinner;
    private HBox runtimeThresholdBox;
    private HBox batteryThresholdBox;
    private Label shutdownWarningLabel;
    private boolean shutdownWarningShown = false;

    // 关机模式常量
    private static final String MODE_POWER_LOSS = "💡 市电断电立即关机";
    private static final String MODE_BATTERY_LOW = "🔋 电池电量低于阈值";
    private static final String MODE_RUNTIME_LOW = "⏰ 剩余时间低于阈值";

    // 监控相关
    private UPSMonitor monitor;
    private Timeline refreshTimeline;
    private Map<String, String> previousData = new HashMap<>();
    private boolean wasOnBattery = false; // 记录是否在电池供电状态

    // 重点监控的数据项
    private static final String[] PRIORITY_KEYS = {
            "battery.charge", "battery.runtime", "input.voltage", "output.voltage",
            "ups.load", "ups.status"
    };

    // 详细信息中需要显示的数据项
    private static final String[] OTHER_KEYS = {
            "battery.type", "device.mfr", "device.model", "ups.mfr", "ups.model"
    };

    // 数据项中文映射
    private static final Map<String, String> KEY_DISPLAY_MAP = new HashMap<>();
    static {
        KEY_DISPLAY_MAP.put("battery.charge", "🔋 电池电量");
        KEY_DISPLAY_MAP.put("battery.runtime", "⏰ 剩余时间");
        KEY_DISPLAY_MAP.put("battery.type", "🔋 电池类型");
        KEY_DISPLAY_MAP.put("input.voltage", "📥 输入电压");
        KEY_DISPLAY_MAP.put("output.voltage", "📤 输出电压");
        KEY_DISPLAY_MAP.put("ups.status", "💫 UPS状态");
        KEY_DISPLAY_MAP.put("ups.load", "📊 负载");
        KEY_DISPLAY_MAP.put("device.mfr", "🏭 制造商");
        KEY_DISPLAY_MAP.put("device.model", "📦 型号");
        KEY_DISPLAY_MAP.put("ups.mfr", "🏭 UPS制造商");
        KEY_DISPLAY_MAP.put("ups.model", "📦 UPS型号");
    }

    // UPS状态映射
    private static final Map<String, String> STATUS_MAP = new HashMap<>();
    static {
        STATUS_MAP.put("OL", "在线供电 🟢");
        STATUS_MAP.put("OB", "电池供电 🔴");
        STATUS_MAP.put("LB", "低电量 ⚠️");
        STATUS_MAP.put("CHRG", "充电中 🔋");
        STATUS_MAP.put("DISCHRG", "放电中 ⚡");
    }

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("🌸 UPS 监控小助手");

        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: linear-gradient(to bottom, #ffeef8, #fff0f5);");

        // 顶部
        VBox topBox = createTopSection();
        root.setTop(topBox);

        // 中间
        VBox centerBox = createCenterSection();
        root.setCenter(centerBox);

        // 底部
        VBox bottomBox = createBottomSection();
        root.setBottom(bottomBox);

        Scene scene = new Scene(root, 1150, 800);
        primaryStage.setScene(scene);
        primaryStage.show();

        primaryStage.setOnCloseRequest(e -> {
            stopMonitoring();
            Platform.exit();
        });
    }

    private VBox createTopSection() {
        VBox topBox = new VBox(8);
        topBox.setPadding(new Insets(20));
        topBox.setStyle("-fx-background-color: linear-gradient(to right, #ff9a9e, #fad0c4, #fbc2eb); " +
                "-fx-background-radius: 15; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.2), 15, 0, 0, 3);");

        Label titleLabel = new Label("🌸 UPS 监控小助手 🌸");
        titleLabel.setFont(Font.font("System", FontWeight.BOLD, 28));
        titleLabel.setTextFill(Color.WHITE);
        titleLabel.setStyle("-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.3), 5, 0, 0, 2);");

        timeLabel = new Label();
        timeLabel.setFont(Font.font("System", FontWeight.BOLD, 14));
        timeLabel.setTextFill(Color.web("#fff0f5"));
        updateTimeLabel();

        statusLabel = new Label("💤 未连接中...");
        statusLabel.setFont(Font.font("System", FontWeight.BOLD, 16));
        statusLabel.setTextFill(Color.web("#ffe4e1"));

        shutdownWarningLabel = new Label();
        shutdownWarningLabel.setFont(Font.font("System", FontWeight.BOLD, 15));
        shutdownWarningLabel.setTextFill(Color.web("#ff1744"));
        shutdownWarningLabel.setStyle("-fx-background-color: rgba(255,255,255,0.9); " +
                "-fx-padding: 8; -fx-background-radius: 10; " +
                "-fx-effect: dropshadow(gaussian, rgba(255,23,68,0.5), 10, 0, 0, 0);");
        shutdownWarningLabel.setVisible(false);

        topBox.getChildren().addAll(titleLabel, timeLabel, statusLabel, shutdownWarningLabel);
        topBox.setAlignment(Pos.CENTER);

        return topBox;
    }

    private VBox createCenterSection() {
        VBox centerBox = new VBox(15);
        centerBox.setPadding(new Insets(15));

        // 重要指标
        Label priorityTitle = new Label("✨ 重要监控指标 ✨");
        priorityTitle.setFont(Font.font("System", FontWeight.BOLD, 20));
        priorityTitle.setTextFill(Color.web("#ff6b9d"));
        priorityTitle.setStyle("-fx-effect: dropshadow(gaussian, rgba(255,107,157,0.3), 5, 0, 0, 1);");

        priorityDataFlow = new FlowPane();
        priorityDataFlow.setHgap(15);
        priorityDataFlow.setVgap(12);
        priorityDataFlow.setPadding(new Insets(20));
        priorityDataFlow.setStyle("-fx-background-color: white; -fx-background-radius: 15; " +
                "-fx-border-color: #ffc0cb; -fx-border-width: 3; -fx-border-radius: 15; " +
                "-fx-effect: dropshadow(gaussian, rgba(255,192,203,0.4), 15, 0, 0, 5);");

        // 其他信息
        Label otherTitle = new Label("📋 详细信息");
        otherTitle.setFont(Font.font("System", FontWeight.BOLD, 18));
        otherTitle.setTextFill(Color.web("#ff6b9d"));

        otherDataFlow = new FlowPane();
        otherDataFlow.setHgap(12);
        otherDataFlow.setVgap(12);
        otherDataFlow.setPadding(new Insets(15));
        otherDataFlow.setStyle("-fx-background-color: #fffafa; -fx-background-radius: 12; " +
                "-fx-border-color: #ffb6c1; -fx-border-width: 2; -fx-border-radius: 12;");

        otherDataPane = new ScrollPane(otherDataFlow);
        otherDataPane.setFitToWidth(true);
        otherDataPane.setMaxHeight(200);
        otherDataPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        centerBox.getChildren().addAll(priorityTitle, priorityDataFlow, otherTitle, otherDataPane);

        return centerBox;
    }

    private VBox createBottomSection() {
        VBox bottomBox = new VBox(15);
        bottomBox.setPadding(new Insets(15));
        bottomBox.setStyle("-fx-background-color: white; -fx-background-radius: 15; " +
                "-fx-border-color: #ffc0cb; -fx-border-width: 2; -fx-border-radius: 15; " +
                "-fx-effect: dropshadow(gaussian, rgba(255,192,203,0.3), 10, 0, 0, 3);");

        // 配置区域
        Label configTitle = new Label("⚙️ 连接配置");
        configTitle.setFont(Font.font("System", FontWeight.BOLD, 16));
        configTitle.setTextFill(Color.web("#ff6b9d"));

        GridPane configGrid = new GridPane();
        configGrid.setHgap(15);
        configGrid.setVgap(10);
        configGrid.setPadding(new Insets(10));

        addConfigRow(configGrid, 0, "🌐 主机:", hostField = new TextField(HOST), 150);
        addConfigRow(configGrid, 1, "🔌 端口:", portField = new TextField(String.valueOf(PORT)), 80);
        addConfigRow(configGrid, 2, "📛 UPS名:", upsNameField = new TextField(UPS_NAME), 120);
        addConfigRow(configGrid, 3, "⏱️ 间隔(秒):", refreshSpinner = new Spinner<>(1, 60, REFRESH_INTERVAL), 80);

        styleTextField(hostField);
        styleTextField(portField);
        styleTextField(upsNameField);
        styleSpinner(refreshSpinner);

        // 自动关机配置
        VBox shutdownConfigBox = createShutdownConfigSection();

        // 控制按钮
        HBox buttonBox = new HBox(15);
        buttonBox.setAlignment(Pos.CENTER);
        buttonBox.setPadding(new Insets(10, 0, 0, 0));

        startButton = createCuteButton("🚀 开始监控", "#ff6b9d", "#ff85ad", 150);
        startButton.setOnAction(e -> startMonitoring());

        stopButton = createCuteButton("⏹️ 停止监控", "#ff4757", "#ff6348", 150);
        stopButton.setDisable(true);
        stopButton.setOnAction(e -> stopMonitoring());

        buttonBox.getChildren().addAll(startButton, stopButton);

        bottomBox.getChildren().addAll(configTitle, configGrid, shutdownConfigBox, buttonBox);

        return bottomBox;
    }

    private VBox createShutdownConfigSection() {
        VBox shutdownBox = new VBox(12);
        shutdownBox.setPadding(new Insets(15));
        shutdownBox.setStyle("-fx-background-color: linear-gradient(to right, #fff5f7, #ffe4e1); " +
                "-fx-padding: 15; -fx-background-radius: 12; " +
                "-fx-border-color: #ffb6c1; -fx-border-width: 2; -fx-border-radius: 12;");

        // 标题行
        HBox titleBox = new HBox(10);
        titleBox.setAlignment(Pos.CENTER_LEFT);

        Label shutdownTitle = new Label("🛡️ 自动关机保护");
        shutdownTitle.setFont(Font.font("System", FontWeight.BOLD, 16));
        shutdownTitle.setTextFill(Color.web("#ff6b9d"));

        autoShutdownCheckBox = new CheckBox("启用自动关机");
        autoShutdownCheckBox.setFont(Font.font("System", FontWeight.BOLD, 13));
        autoShutdownCheckBox.setTextFill(Color.web("#d63384"));
        autoShutdownCheckBox.setStyle("-fx-cursor: hand;");

        titleBox.getChildren().addAll(shutdownTitle, autoShutdownCheckBox);

        // 关机模式选择
        HBox modeBox = new HBox(10);
        modeBox.setAlignment(Pos.CENTER_LEFT);

        Label modeLabel = new Label("📝 关机模式:");
        modeLabel.setFont(Font.font("System", FontWeight.BOLD, 13));
        modeLabel.setTextFill(Color.web("#d63384"));

        shutdownModeCombo = new ComboBox<>();
        shutdownModeCombo.getItems().addAll(MODE_POWER_LOSS, MODE_BATTERY_LOW, MODE_RUNTIME_LOW);
        shutdownModeCombo.setValue(MODE_RUNTIME_LOW);
        shutdownModeCombo.setPrefWidth(220);
        shutdownModeCombo.setDisable(true);
        shutdownModeCombo.setStyle("-fx-background-color: white; -fx-background-radius: 8; " +
                "-fx-border-color: #ffb6c1; -fx-border-width: 2; -fx-border-radius: 8;");

        modeBox.getChildren().addAll(modeLabel, shutdownModeCombo);

        // 剩余时间阈值设置
        runtimeThresholdBox = new HBox(10);
        runtimeThresholdBox.setAlignment(Pos.CENTER_LEFT);

        Label runtimeLabel1 = new Label("⏰ 当剩余时间低于");
        runtimeLabel1.setTextFill(Color.web("#d63384"));

        shutdownTimeSpinner = new Spinner<>(10, 600, 60, 10);
        shutdownTimeSpinner.setPrefWidth(90);
        shutdownTimeSpinner.setDisable(true);
        styleSpinner(shutdownTimeSpinner);

        Label runtimeLabel2 = new Label("秒时关机");
        runtimeLabel2.setTextFill(Color.web("#d63384"));

        runtimeThresholdBox.getChildren().addAll(runtimeLabel1, shutdownTimeSpinner, runtimeLabel2);

        // 电池电量阈值设置
        batteryThresholdBox = new HBox(10);
        batteryThresholdBox.setAlignment(Pos.CENTER_LEFT);
        batteryThresholdBox.setVisible(false);
        batteryThresholdBox.setManaged(false);

        Label batteryLabel1 = new Label("🔋 当电池电量低于");
        batteryLabel1.setTextFill(Color.web("#d63384"));

        batteryLevelSpinner = new Spinner<>(5, 95, 30, 5);
        batteryLevelSpinner.setPrefWidth(90);
        batteryLevelSpinner.setDisable(true);
        styleSpinner(batteryLevelSpinner);

        Label batteryLabel2 = new Label("% 时关机");
        batteryLabel2.setTextFill(Color.web("#d63384"));

        batteryThresholdBox.getChildren().addAll(batteryLabel1, batteryLevelSpinner, batteryLabel2);

        // 警告信息
        HBox warningBox = new HBox(8);
        warningBox.setAlignment(Pos.CENTER_LEFT);
        warningBox.setPadding(new Insets(8));
        warningBox.setStyle("-fx-background-color: #fff3cd; -fx-background-radius: 8; " +
                "-fx-border-color: #ffc107; -fx-border-width: 2; -fx-border-radius: 8;");

        Label warningIcon = new Label("⚠️");
        warningIcon.setFont(Font.font(18));

        Label warningText = new Label("重要提示: 启用后系统会自动关机,请确保已保存所有工作!");
        warningText.setFont(Font.font("System", FontWeight.BOLD, 12));
        warningText.setTextFill(Color.web("#856404"));
        warningText.setWrapText(true);

        warningBox.getChildren().addAll(warningIcon, warningText);

        // 事件监听
        autoShutdownCheckBox.selectedProperty().addListener((obs, old, val) -> {
            shutdownModeCombo.setDisable(!val);
            updateShutdownThresholdVisibility();
        });

        shutdownModeCombo.valueProperty().addListener((obs, old, val) -> {
            updateShutdownThresholdVisibility();
        });

        shutdownBox.getChildren().addAll(titleBox, modeBox, runtimeThresholdBox, batteryThresholdBox, warningBox);

        return shutdownBox;
    }

    private void updateShutdownThresholdVisibility() {
        boolean enabled = autoShutdownCheckBox.isSelected();
        String mode = shutdownModeCombo.getValue();

        if (!enabled) {
            runtimeThresholdBox.setVisible(false);
            runtimeThresholdBox.setManaged(false);
            batteryThresholdBox.setVisible(false);
            batteryThresholdBox.setManaged(false);
            shutdownTimeSpinner.setDisable(true);
            batteryLevelSpinner.setDisable(true);
        } else {
            if (MODE_RUNTIME_LOW.equals(mode)) {
                runtimeThresholdBox.setVisible(true);
                runtimeThresholdBox.setManaged(true);
                batteryThresholdBox.setVisible(false);
                batteryThresholdBox.setManaged(false);
                shutdownTimeSpinner.setDisable(false);
                batteryLevelSpinner.setDisable(true);
            } else if (MODE_BATTERY_LOW.equals(mode)) {
                runtimeThresholdBox.setVisible(false);
                runtimeThresholdBox.setManaged(false);
                batteryThresholdBox.setVisible(true);
                batteryThresholdBox.setManaged(true);
                shutdownTimeSpinner.setDisable(true);
                batteryLevelSpinner.setDisable(false);
            } else { // MODE_POWER_LOSS
                runtimeThresholdBox.setVisible(false);
                runtimeThresholdBox.setManaged(false);
                batteryThresholdBox.setVisible(false);
                batteryThresholdBox.setManaged(false);
                shutdownTimeSpinner.setDisable(true);
                batteryLevelSpinner.setDisable(true);
            }
        }
    }

    private void styleTextField(TextField field) {
        field.setStyle("-fx-background-color: white; -fx-background-radius: 8; " +
                "-fx-border-color: #ffb6c1; -fx-border-width: 2; -fx-border-radius: 8; " +
                "-fx-padding: 5;");
    }

    private void styleSpinner(Spinner<?> spinner) {
        spinner.setStyle("-fx-background-color: white; -fx-background-radius: 8; " +
                "-fx-border-color: #ffb6c1; -fx-border-width: 2; -fx-border-radius: 8;");
    }

    private void addConfigRow(GridPane grid, int col, String labelText, Control control, int width) {
        Label label = new Label(labelText);
        label.setFont(Font.font("System", FontWeight.BOLD, 13));
        label.setTextFill(Color.web("#ff6b9d"));
        control.setPrefWidth(width);
        grid.add(label, col * 2, 0);
        grid.add(control, col * 2 + 1, 0);
    }

    private Button createCuteButton(String text, String color1, String color2, int width) {
        Button button = new Button(text);
        button.setStyle(String.format(
                "-fx-background-color: linear-gradient(to bottom, %s, %s); " +
                        "-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 14; " +
                        "-fx-background-radius: 20; -fx-cursor: hand; " +
                        "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.3), 8, 0, 0, 3);",
                color1, color2));
        button.setPrefWidth(width);
        button.setPrefHeight(45);

        button.setOnMouseEntered(e ->
                button.setStyle(String.format(
                        "-fx-background-color: linear-gradient(to top, %s, %s); " +
                                "-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 14; " +
                                "-fx-background-radius: 20; -fx-cursor: hand; " +
                                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.4), 12, 0, 0, 4); " +
                                "-fx-scale-y: 1.05; -fx-scale-x: 1.05;",
                        color1, color2))
        );

        button.setOnMouseExited(e ->
                button.setStyle(String.format(
                        "-fx-background-color: linear-gradient(to bottom, %s, %s); " +
                                "-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 14; " +
                                "-fx-background-radius: 20; -fx-cursor: hand; " +
                                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.3), 8, 0, 0, 3);",
                        color1, color2))
        );

        return button;
    }

    private void startMonitoring() {
        String host = hostField.getText().trim();
        int port = Integer.parseInt(portField.getText().trim());
        String upsName = upsNameField.getText().trim();
        int interval = refreshSpinner.getValue();

        startButton.setDisable(true);
        stopButton.setDisable(false);
        setControlsDisabled(true);

        updateStatus("🔄 正在连接中...", Color.web("#ff9800"));

        new Thread(() -> {
            try {
                monitor = new UPSMonitor(host, port, USERNAME, PASSWORD, upsName);
                monitor.connect();

                Platform.runLater(() -> {
                    updateStatus("✅ 连接成功啦!", Color.web("#4caf50"));
                    startRefreshTimer(interval);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    updateStatus("❌ 连接失败了: " + e.getMessage(), Color.web("#f44336"));
                    stopMonitoring();
                    showError("连接失败", e.getMessage());
                });
            }
        }).start();
    }

    private void stopMonitoring() {
        if (refreshTimeline != null) {
            refreshTimeline.stop();
        }

        if (monitor != null) {
            try {
                monitor.disconnect();
            } catch (Exception e) {
                e.printStackTrace();
            }
            monitor = null;
        }

        startButton.setDisable(false);
        stopButton.setDisable(true);
        setControlsDisabled(false);

        updateStatus("💤 未连接中...", Color.GRAY);
        clearDataDisplay();
        shutdownWarningLabel.setVisible(false);
        shutdownWarningShown = false;
        wasOnBattery = false;
    }

    private void setControlsDisabled(boolean disabled) {
        hostField.setDisable(disabled);
        portField.setDisable(disabled);
        upsNameField.setDisable(disabled);
        refreshSpinner.setDisable(disabled);
        autoShutdownCheckBox.setDisable(disabled);
        if (!autoShutdownCheckBox.isSelected()) {
            shutdownModeCombo.setDisable(true);
        } else {
            shutdownModeCombo.setDisable(disabled);
        }
        updateShutdownThresholdVisibility();
    }

    private void startRefreshTimer(int interval) {
        refreshTimeline = new Timeline(new KeyFrame(Duration.seconds(interval), e -> refreshData()));
        refreshTimeline.setCycleCount(Timeline.INDEFINITE);
        refreshTimeline.play();
        refreshData();
    }

    private void refreshData() {
        if (monitor == null) return;

        new Thread(() -> {
            try {
                Map<String, String> data = monitor.getUPSData();
                Platform.runLater(() -> {
                    updateDataDisplay(data);
                    updateTimeLabel();
                    checkAutoShutdown(data);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    updateStatus("❌ 获取数据失败: " + e.getMessage(), Color.web("#f44336"));
                    stopMonitoring();
                });
            }
        }).start();
    }

    private void checkAutoShutdown(Map<String, String> data) {
        if (!autoShutdownCheckBox.isSelected()) {
            shutdownWarningLabel.setVisible(false);
            shutdownWarningShown = false;
            wasOnBattery = false;
            return;
        }

        String mode = shutdownModeCombo.getValue();
        String status = data.get("ups.status");
        boolean shouldShutdown = false;
        String reason = "";

        // 检查是否在电池供电
        boolean isOnBattery = status != null && status.contains("OB");

        if (MODE_POWER_LOSS.equals(mode)) {
            // 市电断电立即关机模式
            if (isOnBattery && !wasOnBattery) {
                shouldShutdown = true;
                reason = "检测到市电断电";
            }
        } else if (MODE_BATTERY_LOW.equals(mode)) {
            // 电池电量低于阈值
            String chargeStr = data.get("battery.charge");
            if (chargeStr != null) {
                try {
                    int charge = Integer.parseInt(chargeStr);
                    int threshold = batteryLevelSpinner.getValue();
                    if (charge <= threshold) {
                        shouldShutdown = true;
                        reason = String.format("电池电量 %d%% 低于阈值 %d%%", charge, threshold);
                    }
                } catch (NumberFormatException e) {
                    // 忽略解析错误
                }
            }
        } else if (MODE_RUNTIME_LOW.equals(mode)) {
            // 剩余时间低于阈值
            String runtimeStr = data.get("battery.runtime");
            if (runtimeStr != null) {
                try {
                    int runtime = Integer.parseInt(runtimeStr);
                    int threshold = shutdownTimeSpinner.getValue();
                    if (runtime <= threshold) {
                        shouldShutdown = true;
                        reason = String.format("剩余时间 %d 秒低于阈值 %d 秒", runtime, threshold);
                    }
                } catch (NumberFormatException e) {
                    // 忽略解析错误
                }
            }
        }

        wasOnBattery = isOnBattery;

        if (shouldShutdown && !shutdownWarningShown) {
            shutdownWarningShown = true;
            shutdownWarningLabel.setText("🚨 警告: " + reason);
            shutdownWarningLabel.setVisible(true);
            showShutdownConfirmation(reason);
        } else if (!shouldShutdown) {
            shutdownWarningLabel.setVisible(false);
            shutdownWarningShown = false;
        }
    }

    private void showShutdownConfirmation(String reason) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("🚨 自动关机警告");
        alert.setHeaderText("即将执行自动关机!");
        alert.setContentText(String.format(
                "触发原因: %s\n\n" +
                        "系统将在10秒后自动关机!\n" +
                        "请立即保存所有工作!\n\n" +
                        "点击\"立即关机\"马上关机\n" +
                        "点击\"取消关机\"停止自动关机功能", reason));

        ButtonType shutdownButton = new ButtonType("💥 立即关机", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButton = new ButtonType("🛑 取消关机", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(shutdownButton, cancelButton);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == shutdownButton) {
            performShutdown();
        } else {
            autoShutdownCheckBox.setSelected(false);
            shutdownWarningLabel.setVisible(false);
            shutdownWarningShown = false;
            wasOnBattery = false;
        }
    }

    private void performShutdown() {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            String command;

            if (os.contains("win")) {
                command = "shutdown /s /t 10 /c \"UPS电量不足,系统即将关机\"";
            } else if (os.contains("mac")) {
                command = "sudo shutdown -h +1";
            } else {
                command = "sudo shutdown -h +1";
            }

            Runtime.getRuntime().exec(command);

            Alert info = new Alert(Alert.AlertType.INFORMATION);
            info.setTitle("✅ 关机命令已执行");
            info.setHeaderText(null);
            info.setContentText("系统关机命令已发送\n程序将自动退出\n再见! 👋");
            info.showAndWait();

            Platform.exit();
        } catch (IOException e) {
            showError("关机失败", "无法执行关机命令: " + e.getMessage());
        }
    }

    private void updateDataDisplay(Map<String, String> data) {
        priorityDataFlow.getChildren().clear();
        otherDataFlow.getChildren().clear();

        // 动态添加重要指标到FlowPane
        for (String key : PRIORITY_KEYS) {
            if (data.containsKey(key)) {
                String displayValue = formatValue(key, data.get(key));
                boolean changed = previousData.containsKey(key) && !previousData.get(key).equals(data.get(key));

                VBox box = createDataBox(key, displayValue, changed, true);
                priorityDataFlow.getChildren().add(box);
            }
        }

        // 动态添加详细信息到FlowPane
        for (String key : OTHER_KEYS) {
            if (data.containsKey(key)) {
                String displayValue = formatValue(key, data.get(key));
                boolean changed = previousData.containsKey(key) && !previousData.get(key).equals(data.get(key));

                VBox box = createDataBox(key, displayValue, changed, false);
                otherDataFlow.getChildren().add(box);
            }
        }

        previousData = new HashMap<>(data);
    }

    private VBox createDataBox(String key, String value, boolean changed, boolean isPriority) {
        VBox box = new VBox(6);
        box.setPadding(new Insets(10));
        box.setAlignment(Pos.CENTER_LEFT);

        // 为所有数据框设置固定宽度，使其在FlowPane中对齐
        if (isPriority) {
            box.setPrefWidth(250);
            box.setMinWidth(250);
        } else {
            box.setPrefWidth(200);
            box.setMinWidth(200);
        }

        String bgColor;
        String borderColor;

        if (changed) {
            bgColor = "#fff8dc";
            borderColor = "#ffd700";
        } else if (isPriority) {
            bgColor = "linear-gradient(to bottom right, #fff0f5, #ffe4e1)";
            borderColor = "#ffb6c1";
        } else {
            bgColor = "#fffafa";
            borderColor = "#ffc0cb";
        }

        box.setStyle(String.format("-fx-background-color: %s; -fx-background-radius: 10; " +
                        "-fx-border-color: %s; -fx-border-width: 2; -fx-border-radius: 10; " +
                        "-fx-effect: dropshadow(gaussian, rgba(255,182,193,0.3), 5, 0, 0, 2);",
                bgColor, borderColor));

        String displayName = KEY_DISPLAY_MAP.getOrDefault(key, key);
        Label keyLabel = new Label(displayName);
        keyLabel.setFont(Font.font("System", FontWeight.BOLD, isPriority ? 13 : 12));
        keyLabel.setTextFill(Color.web("#d63384"));

        Label valueLabel = new Label(value);
        valueLabel.setFont(Font.font("Monospace", FontWeight.BOLD, isPriority ? 17 : 14));
        valueLabel.setTextFill(changed ? Color.web("#ff6b35") : Color.web("#2c3e50"));
        valueLabel.setWrapText(true);

        HBox valueBox = new HBox(8);
        valueBox.setAlignment(Pos.CENTER_LEFT);
        valueBox.getChildren().add(valueLabel);
        if (changed) {
            Label changeIcon = new Label("✨");
            changeIcon.setFont(Font.font(16));
            valueBox.getChildren().add(changeIcon);
        }

        box.getChildren().addAll(keyLabel, valueBox);
        return box;
    }

    private String formatValue(String key, String value) {
        if (value == null) return "N/A";

        // 状态特殊处理
        if (key.equals("ups.status")) {
            String[] statuses = value.split(" ");
            StringBuilder result = new StringBuilder();
            for (String status : statuses) {
                if (result.length() > 0) result.append(" ");
                result.append(STATUS_MAP.getOrDefault(status, status));
            }
            return result.toString();
        }

        // 电池电量
        if (key.equals("battery.charge")) {
            return value + " %";
        }

        // 剩余时间
        if (key.equals("battery.runtime")) {
            try {
                int seconds = Integer.parseInt(value);
                int minutes = seconds / 60;
                int secs = seconds % 60;
                return String.format("%d 分 %d 秒", minutes, secs);
            } catch (NumberFormatException e) {
                return value + " 秒";
            }
        }

        // 电压
        if (key.contains("voltage")) {
            return value + " V";
        }

        // 频率
        if (key.contains("frequency")) {
            return value + " Hz";
        }

        // 负载
        if (key.equals("ups.load")) {
            return value + " %";
        }

        // 功率
        if (key.contains("power")) {
            return value + " W";
        }

        return value;
    }

    private void clearDataDisplay() {
        priorityDataFlow.getChildren().clear();
        otherDataFlow.getChildren().clear();
        previousData.clear();
    }

    private void updateStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setTextFill(color);
    }

    private void updateTimeLabel() {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        timeLabel.setText("📅 " + time);
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("❌ " + title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static void main(String[] args) {
        launch(args);
    }
}