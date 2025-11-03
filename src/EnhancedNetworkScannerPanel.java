import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.net.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;

class NetworkScannerPanel extends JPanel {
    private JTextField ipRangeField;
    private JTextField startPortField, endPortField;
    private JButton scanButton, stopButton;
    private JTextArea logArea;
    private JTable resultTable;
    private DefaultTableModel tableModel;
    private JProgressBar progressBar;
    private JComboBox<String> commonPortsCombo;
    private JTextArea portInfoArea;
    private boolean scanning = false;
    private ExecutorService executor;
    private Image backgroundImage;

    public NetworkScannerPanel(Color primary, Color secondary, Color accent,
                               Color danger, Color bgColor, Color cardColor) {
        setLayout(new BorderLayout());
        loadBackgroundImage();
        initializeComponents(primary, secondary, accent, danger, bgColor, cardColor);
    }

    private void loadBackgroundImage() {
        try {
            java.net.URL imageURL = getClass().getResource("/background.gif");
            if (imageURL != null) {
                backgroundImage = new ImageIcon(imageURL).getImage();
            } else {
                // Try alternative locations
                try {
                    backgroundImage = new ImageIcon("background.gif").getImage();
                } catch (Exception e1) {
                    try {
                        backgroundImage = new ImageIcon("src/background.gif").getImage();
                    } catch (Exception e2) {
                        System.out.println("Warning: background.gif not found");
                        backgroundImage = null;
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Error loading background: " + e.getMessage());
            backgroundImage = null;
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (backgroundImage != null) {
            Graphics2D g2d = (Graphics2D) g;
            // Draw background image scaled to fit the panel
            g2d.drawImage(backgroundImage, 0, 0, getWidth(), getHeight(), this);
        }
    }

    private void initializeComponents(Color primary, Color secondary, Color accent,
                                      Color danger, Color bgColor, Color cardColor) {
        // Create main content panel with transparency
        JPanel contentPanel = new JPanel();
        contentPanel.setLayout(new BoxLayout(contentPanel, BoxLayout.Y_AXIS));
        contentPanel.setOpaque(false); // Make transparent to show background
        contentPanel.setBorder(BorderFactory.createEmptyBorder(20, 30, 20, 30));

        // Wrap in scroll pane
        JScrollPane scrollPane = new JScrollPane(contentPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        // Title
        JLabel title = new JLabel("Network Scanner");
        title.setFont(new Font("Segoe UI", Font.BOLD, 28));
        title.setForeground(primary);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));

        // Input panel
        JPanel inputPanel = createCardPanel(cardColor, 800, 200);
        inputPanel.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 10, 10, 10);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // IP Range
        JLabel ipLabel = new JLabel("IP Range:");
        ipLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0;
        inputPanel.add(ipLabel, gbc);

        ipRangeField = new JTextField("192.168.1.1-100");
        styleTextField(ipRangeField);
        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 1.0;
        inputPanel.add(ipRangeField, gbc);

        // Port Range
        JLabel portLabel = new JLabel("Port Range:");
        portLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0;
        inputPanel.add(portLabel, gbc);

        JPanel portPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        portPanel.setOpaque(false);

        startPortField = new JTextField("1", 5);
        endPortField = new JTextField("1000", 5);
        styleTextField(startPortField);
        styleTextField(endPortField);

        portPanel.add(startPortField);
        portPanel.add(new JLabel(" to "));
        portPanel.add(endPortField);

        gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 1.0;
        inputPanel.add(portPanel, gbc);

        // Common ports combo
        JLabel commonPortsLabel = new JLabel("Common Ports:");
        commonPortsLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
        gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0;
        inputPanel.add(commonPortsLabel, gbc);

        String[] commonPorts = {"Custom", "Web Services (80,443,8080)", "All Common (1-1000)", "Full Scan (1-65535)"};
        commonPortsCombo = new JComboBox<>(commonPorts);
        commonPortsCombo.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        commonPortsCombo.addActionListener(e -> {
            String selected = (String) commonPortsCombo.getSelectedItem();
            switch (selected) {
                case "Web Services (80,443,8080)":
                    startPortField.setText("80");
                    endPortField.setText("8080");
                    break;
                case "All Common (1-1000)":
                    startPortField.setText("1");
                    endPortField.setText("1000");
                    break;
                case "Full Scan (1-65535)":
                    startPortField.setText("1");
                    endPortField.setText("65535");
                    break;
            }
        });
        gbc.gridx = 1; gbc.gridy = 2; gbc.weightx = 1.0;
        inputPanel.add(commonPortsCombo, gbc);

        // Button panel
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 0));
        buttonPanel.setOpaque(false);
        buttonPanel.setMaximumSize(new Dimension(800, 60));

        scanButton = new JButton("Start Scan");
        stopButton = new JButton("Stop Scan");
        styleButton(scanButton, accent);
        styleButton(stopButton, danger);
        stopButton.setEnabled(false);

        scanButton.addActionListener(e -> startScan());
        stopButton.addActionListener(e -> stopScan());

        buttonPanel.add(scanButton);
        buttonPanel.add(stopButton);

        // Progress bar
        progressBar = new JProgressBar();
        progressBar.setStringPainted(true);
        progressBar.setVisible(false);
        progressBar.setPreferredSize(new Dimension(800, 25));
        progressBar.setMaximumSize(new Dimension(800, 25));

        // Results table
        JPanel resultsPanel = createCardPanel(cardColor, 800, 250);
        resultsPanel.setLayout(new BorderLayout());

        JLabel resultsLabel = new JLabel("Scan Results");
        resultsLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        resultsLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));

        String[] columns = {"IP Address", "Port", "Status", "Service", "Description"};
        tableModel = new DefaultTableModel(columns, 0);
        resultTable = new JTable(tableModel);
        resultTable.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        resultTable.setRowHeight(25);

        JScrollPane tableScroll = new JScrollPane(resultTable);
        tableScroll.setPreferredSize(new Dimension(780, 200));

        resultsPanel.add(resultsLabel, BorderLayout.NORTH);
        resultsPanel.add(tableScroll, BorderLayout.CENTER);

        // Log area
        JPanel logPanel = createCardPanel(cardColor, 800, 200);
        logPanel.setLayout(new BorderLayout());

        JLabel logLabel = new JLabel("Scan Log");
        logLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        logLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Consolas", Font.PLAIN, 12));
        logArea.setBackground(new Color(250, 250, 250));

        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setPreferredSize(new Dimension(780, 150));

        logPanel.add(logLabel, BorderLayout.NORTH);
        logPanel.add(logScroll, BorderLayout.CENTER);

        // Port info area
        JPanel infoPanel = createCardPanel(cardColor, 800, 150);
        infoPanel.setLayout(new BorderLayout());

        JLabel infoLabel = new JLabel("Port Information");
        infoLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        infoLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));

        portInfoArea = new JTextArea();
        portInfoArea.setEditable(false);
        portInfoArea.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        portInfoArea.setBackground(new Color(250, 250, 250));
        portInfoArea.setText("Select a common port or enter custom range for details.");

        JScrollPane infoScroll = new JScrollPane(portInfoArea);
        infoScroll.setPreferredSize(new Dimension(780, 100));

        infoPanel.add(infoLabel, BorderLayout.NORTH);
        infoPanel.add(infoScroll, BorderLayout.CENTER);

        // Add all components to content panel
        contentPanel.add(title);
        contentPanel.add(Box.createRigidArea(new Dimension(0, 20)));
        contentPanel.add(inputPanel);
        contentPanel.add(Box.createRigidArea(new Dimension(0, 15)));
        contentPanel.add(buttonPanel);
        contentPanel.add(Box.createRigidArea(new Dimension(0, 15)));
        contentPanel.add(progressBar);
        contentPanel.add(Box.createRigidArea(new Dimension(0, 20)));
        contentPanel.add(resultsPanel);
        contentPanel.add(Box.createRigidArea(new Dimension(0, 20)));
        contentPanel.add(logPanel);
        contentPanel.add(Box.createRigidArea(new Dimension(0, 20)));
        contentPanel.add(infoPanel);

        // Add table selection listener for port info
        resultTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = resultTable.getSelectedRow();
                if (row != -1) {
                    int port = (int) tableModel.getValueAt(row, 1);
                    updatePortInfo(port);
                }
            }
        });
    }

    // ... (KEEP ALL YOUR EXISTING METHODS EXACTLY THE SAME from startScan() onward)
    // Only the initialization and background loading was fixed above

    private void startScan() {
        String ipRange = ipRangeField.getText().trim();
        int startPort, endPort;

        try {
            startPort = Integer.parseInt(startPortField.getText().trim());
            endPort = Integer.parseInt(endPortField.getText().trim());

            if (startPort < 1 || endPort > 65535 || startPort > endPort) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this,
                    "Invalid port range. Ports must be between 1-65535.",
                    "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        tableModel.setRowCount(0);
        logArea.setText("");
        scanning = true;
        scanButton.setEnabled(false);
        stopButton.setEnabled(true);
        progressBar.setVisible(true);
        progressBar.setIndeterminate(true);

        executor = Executors.newFixedThreadPool(20);

        SwingWorker<Void, String> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                try {
                    List<String> ips = parseIPRange(ipRange);
                    if (ips.isEmpty()) {
                        publish("Error: No valid IP addresses found. Check your IP range format.");
                        return null;
                    }

                    int totalScans = ips.size() * (endPort - startPort + 1);
                    final int[] scannedCount = {0};
                    final int[] openPortsFound = {0};

                    publish("Starting scan of " + ips.size() + " IPs, ports " + startPort + "-" + endPort);
                    publish("Total scans to perform: " + totalScans);

                    SwingUtilities.invokeLater(() -> {
                        progressBar.setIndeterminate(false);
                        progressBar.setMaximum(totalScans);
                        progressBar.setValue(0);
                    });

                    List<Future<?>> futures = new ArrayList<>();

                    for (String ip : ips) {
                        if (!scanning) break;

                        for (int port = startPort; port <= endPort; port++) {
                            if (!scanning) break;

                            final int currentPort = port;
                            final String currentIP = ip;

                            Future<?> future = executor.submit(() -> {
                                try {
                                    if (InetAddress.getByName(currentIP).isReachable(1000)) {
                                        try (Socket socket = new Socket()) {
                                            socket.connect(new InetSocketAddress(currentIP, currentPort), 1500);
                                            String service = getServiceName(currentPort);
                                            String description = getPortDescription(currentPort);
                                            addResult(currentIP, currentPort, "OPEN", service, description);
                                            openPortsFound[0]++;
                                            publish("✓ OPEN: " + currentIP + ":" + currentPort + " (" + service + ")");
                                        }
                                    }
                                } catch (IOException ignored) {
                                } catch (Exception e) {
                                    publish("Error scanning " + currentIP + ":" + currentPort + " - " + e.getMessage());
                                }

                                scannedCount[0]++;
                                SwingUtilities.invokeLater(() -> {
                                    progressBar.setValue(scannedCount[0]);
                                    progressBar.setString(scannedCount[0] + " / " + totalScans + " (" + openPortsFound[0] + " open)");
                                });
                            });

                            futures.add(future);
                        }
                    }

                    for (Future<?> future : futures) {
                        if (!scanning) break;
                        try {
                            future.get(10, TimeUnit.SECONDS);
                        } catch (Exception e) {
                        }
                    }

                    executor.shutdown();
                    boolean terminated = executor.awaitTermination(10, TimeUnit.SECONDS);

                    if (!terminated) {
                        executor.shutdownNow();
                    }

                    publish("Scan completed! Found " + openPortsFound[0] + " open ports.");

                } catch (Exception e) {
                    publish("Scan error: " + e.getMessage());
                }
                return null;
            }

            @Override
            protected void process(List<String> chunks) {
                for (String msg : chunks) {
                    log(msg);
                }
            }

            @Override
            protected void done() {
                scanning = false;
                scanButton.setEnabled(true);
                stopButton.setEnabled(false);
                progressBar.setVisible(false);
            }
        };

        worker.execute();
    }

    private void stopScan() {
        scanning = false;
        if (executor != null && !executor.isShutdown()) {
            executor.shutdownNow();
            try {
                if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        log("Scan stopped by user.");
    }

    private List<String> parseIPRange(String ipRange) {
        List<String> ips = new ArrayList<>();

        try {
            if (ipRange.contains("-")) {
                String base = ipRange.substring(0, ipRange.lastIndexOf('.') + 1);
                String rangePart = ipRange.substring(ipRange.lastIndexOf('.') + 1);
                String[] rangeParts = rangePart.split("-");

                if (rangeParts.length == 2) {
                    int start = Integer.parseInt(rangeParts[0].trim());
                    int end = Integer.parseInt(rangeParts[1].trim());

                    for (int i = start; i <= end; i++) {
                        ips.add(base + i);
                    }
                }
            } else if (ipRange.contains("/")) {
                String[] parts = ipRange.split("/");
                if (parts.length == 2) {
                    String network = parts[0];
                    int prefix = Integer.parseInt(parts[1]);
                    if (prefix == 24) {
                        String base = network.substring(0, network.lastIndexOf('.') + 1);
                        for (int i = 1; i <= 254; i++) {
                            ips.add(base + i);
                        }
                    }
                }
            } else {
                ips.add(ipRange);
            }
        } catch (Exception e) {
            log("Error parsing IP range: " + e.getMessage());
            log("Use format: 192.168.1.1-100 or single IP");
        }

        return ips;
    }

    private void updatePortInfo(int port) {
        String service = getServiceName(port);
        String description = getPortDescription(port);

        String info = "Port: " + port + "\n" +
                "Service: " + service + "\n" +
                "Description: " + description + "\n\n" +
                "Status: Commonly used for " + description.toLowerCase();

        portInfoArea.setText(info);
    }

    private String getServiceName(int port) {
        return switch (port) {
            case 20, 21 -> "FTP";
            case 22 -> "SSH";
            case 23 -> "Telnet";
            case 25 -> "SMTP";
            case 53 -> "DNS";
            case 80 -> "HTTP";
            case 110 -> "POP3";
            case 143 -> "IMAP";
            case 443 -> "HTTPS";
            case 3306 -> "MySQL";
            case 3389 -> "RDP";
            case 5432 -> "PostgreSQL";
            case 8080 -> "HTTP-Alt";
            default -> "Unknown";
        };
    }

    private String getPortDescription(int port) {
        return switch (port) {
            case 20, 21 -> "File Transfer Protocol";
            case 22 -> "Secure Shell";
            case 23 -> "Telnet (Insecure)";
            case 25 -> "Email (SMTP)";
            case 53 -> "Domain Name System";
            case 80 -> "Web Server";
            case 110 -> "Email (POP3)";
            case 143 -> "Email (IMAP)";
            case 443 -> "Secure Web Server";
            case 3306 -> "MySQL Database";
            case 3389 -> "Remote Desktop";
            case 5432 -> "PostgreSQL DB";
            case 8080 -> "HTTP Alternate";
            default -> "Custom Service";
        };
    }

    private void addResult(String ip, int port, String status, String service, String description) {
        SwingUtilities.invokeLater(() ->
                tableModel.addRow(new Object[]{ip, port, status, service, description})
        );
    }

    private void log(String message) {
        SwingUtilities.invokeLater(() -> {
            logArea.append("[" + new java.util.Date().toString().split(" ")[3] + "] " + message + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    private JPanel createCardPanel(Color color, int width, int height) {
        JPanel panel = new JPanel();
        panel.setBackground(new Color(color.getRed(), color.getGreen(), color.getBlue(), 240));
        panel.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(200, 200, 200), 1),
                BorderFactory.createEmptyBorder(15, 20, 15, 20)
        ));
        panel.setPreferredSize(new Dimension(width, height));
        panel.setMaximumSize(new Dimension(width, height));
        return panel;
    }

    private void styleTextField(JTextField field) {
        field.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        field.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(150, 150, 150), 1),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)
        ));
    }

    private void styleButton(JButton button, Color color) {
        button.setBackground(color);
        button.setForeground(Color.WHITE);
        button.setFont(new Font("Segoe UI", Font.BOLD, 14));
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(color.darker(), 1),
                BorderFactory.createEmptyBorder(10, 20, 10, 20)
        ));
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));

        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent evt) {
                button.setBackground(color.brighter());
            }
            public void mouseExited(MouseEvent evt) {
                button.setBackground(color);
            }
        });
    }
}