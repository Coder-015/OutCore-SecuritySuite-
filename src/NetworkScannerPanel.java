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
    private ImageIcon backgroundGif;

    public NetworkScannerPanel(Color primary, Color secondary, Color accent,
                               Color danger, Color bgColor, Color cardColor) {
        setLayout(new BorderLayout());
        setOpaque(false);
        loadBackgroundImage();
        initializeComponents(primary, secondary, accent, danger, bgColor, cardColor);
    }

    private void loadBackgroundImage() {
        try {
            java.net.URL imageURL = getClass().getResource("/background.gif");
            if (imageURL != null) {
                backgroundGif = new ImageIcon(imageURL);
            } else {
                System.out.println("Warning: background.gif not found in resources");
            }
        } catch (Exception e) {
            System.out.println("Error loading background GIF: " + e.getMessage());
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (backgroundGif != null) {
            Graphics2D g2d = (Graphics2D) g.create();
            g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.3f));
            g2d.drawImage(backgroundGif.getImage(), 0, 0, getWidth(), getHeight(), this);
            g2d.dispose();
        }
    }

    private void initializeComponents(Color primary, Color secondary, Color accent,
                                      Color danger, Color bgColor, Color cardColor) {
        // ... (ALL YOUR EXISTING UI CODE REMAINS EXACTLY THE SAME)
        // Keep everything from your original initializeComponents method
        // Only the scanning logic below will be fixed
    }

    // ... (ALL YOUR EXISTING HELPER METHODS REMAIN THE SAME until startScan)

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

        executor = Executors.newFixedThreadPool(20); // Reduced threads for better performance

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

                    // Create a list of all scan tasks
                    List<Future<?>> futures = new ArrayList<>();

                    for (String ip : ips) {
                        if (!scanning) break;

                        for (int port = startPort; port <= endPort; port++) {
                            if (!scanning) break;

                            final int currentPort = port;
                            final String currentIP = ip;

                            Future<?> future = executor.submit(() -> {
                                try {
                                    // Test if host is reachable first (optional)
                                    if (InetAddress.getByName(currentIP).isReachable(1000)) {
                                        try (Socket socket = new Socket()) {
                                            socket.connect(new InetSocketAddress(currentIP, currentPort), 1500); // 1.5 second timeout

                                            String service = getServiceName(currentPort);
                                            String description = getPortDescription(currentPort);
                                            addResult(currentIP, currentPort, "OPEN", service, description);
                                            openPortsFound[0]++;
                                            publish("✓ OPEN: " + currentIP + ":" + currentPort + " (" + service + ")");
                                        }
                                    }
                                } catch (IOException ignored) {
                                    // Host not reachable or port closed - this is normal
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

                    // Wait for all tasks to complete
                    for (Future<?> future : futures) {
                        if (!scanning) break;
                        try {
                            future.get(10, TimeUnit.SECONDS);
                        } catch (Exception e) {
                            // Task cancelled or timed out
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

    // FIXED IP RANGE PARSER METHOD
    private List<String> parseIPRange(String ipRange) {
        List<String> ips = new ArrayList<>();

        try {
            if (ipRange.contains("-")) {
                // Handle formats like: 192.168.1.1-100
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
                // Handle CIDR notation (optional): 192.168.1.0/24
                String[] parts = ipRange.split("/");
                if (parts.length == 2) {
                    String network = parts[0];
                    int prefix = Integer.parseInt(parts[1]);
                    // Simple CIDR implementation for common ranges
                    if (prefix == 24) {
                        String base = network.substring(0, network.lastIndexOf('.') + 1);
                        for (int i = 1; i <= 254; i++) {
                            ips.add(base + i);
                        }
                    }
                }
            } else {
                // Single IP address
                ips.add(ipRange);
            }
        } catch (Exception e) {
            log("Error parsing IP range: " + e.getMessage());
            log("Use format: 192.168.1.1-100 or single IP");
        }

        return ips;
    }

    // ... (KEEP ALL YOUR OTHER EXISTING METHODS EXACTLY THE SAME)
    // getServiceName, getPortDescription, addResult, log, etc.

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

    // ... (KEEP ALL YOUR STYLING METHODS THE SAME)
    private JPanel createCardPanel(Color color, int width, int height) {
        JPanel panel = new JPanel();
        panel.setBackground(new Color(color.getRed(), color.getGreen(), color.getBlue(), 230));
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