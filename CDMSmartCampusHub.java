import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

/**
 * Colegio de Muntinlupa (CDM) - Smart Campus Hub (Java Swing Version)
 *
 * NOTE: This file MUST be named CDMSmartCampusHub.java (same as the public class).
 *
 * Features:
 * - Blue (#0F4C81) & Yellow (#FFC72C) CDM Theme
 * - Automatic 16:9 widescreen window mode during lunch hours (12:00 PM - 1:00 PM)
 * - Interactive 2D Map of Connected Building A (4 Floors) & Building B (6 Floors)
 * - Dynamic Floor Plan switching (1F to 6F) with interactive room selection & route calculation
 * - News & Announcements Bulletin Hub
 * - Live Office Availability Tracker with search filtering
 * - Academic Calendar with custom reminder addition
 * - Rules & Guidelines Code of Conduct tab
 * - Synthesized Audio Effects using Java Sound API
 */
@SuppressWarnings({"serial", "this-escape"})
public class CDMSmartCampusHub extends JFrame {

    private static final long serialVersionUID = 1L;

    // --- CDM Theme Colors ---
    private static final Color CDM_BLUE = new Color(15, 76, 129);
    private static final Color CDM_DARK_BLUE = new Color(10, 51, 87);
    private static final Color CDM_YELLOW = new Color(255, 199, 44);
    private static final Color CDM_LIGHT_YELLOW = new Color(255, 243, 205);
    private static final Color BG_LIGHT = new Color(248, 250, 252);
    private static final Color BTN_NEUTRAL = new Color(241, 245, 249);

    // --- Window Dimensions & Lunch Schedule (12:00 PM - 1:00 PM) ---
    private static final Dimension DEFAULT_SIZE = new Dimension(1100, 750);
    private static final Dimension MIN_SIZE = new Dimension(950, 650);
    private static final LocalTime LUNCH_START = LocalTime.of(12, 0);
    private static final LocalTime LUNCH_END = LocalTime.of(13, 0);

    // --- Map drawing area (logical size, centered inside the canvas) ---
    private static final int MAP_WIDTH = 840;
    private static final int MAP_HEIGHT = 500;
    private static final int CORRIDOR_Y = 250;

    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("EEE, MMM dd yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter HOURS_FORMAT = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    // --- State Variables ---
    private int currentFloor = 1;
    private boolean soundEnabled = true;
    private String selectedStartLocation = "";
    private String selectedEndLocation = "";
    private boolean showRoute = false;
    private Boolean lastLunchModeState = null;
    private RoomData selectedRoom = null;

    // --- Swing Components ---
    private JLabel clockLabel;
    private JLabel dateLabel;
    private final JPanel mainContentPanel;
    private final CardLayout cardLayout;
    private CampusMapCanvas mapCanvas;
    private JComboBox<String> startCombo;
    private JComboBox<String> endCombo;
    private JLabel floorBadgeLabel;
    private JLabel selectedRoomInfoLabel;
    private final List<JButton> floorButtons = new ArrayList<>();

    // --- Data Models ---
    private DefaultTableModel officeTableModel;
    private DefaultTableModel calendarTableModel;
    private TableRowSorter<DefaultTableModel> officeSorter;
    private final List<RoomData> currentFloorRooms = new ArrayList<>();
    private final List<OfficeInfo> offices = new ArrayList<>();

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ClassNotFoundException | InstantiationException
                     | IllegalAccessException | UnsupportedLookAndFeelException ex) {
                // Fall back to the default Swing look and feel.
            }
            new CDMSmartCampusHub().setVisible(true);
        });
    }

    public CDMSmartCampusHub() {
        setTitle("Colegio de Muntinlupa - Smart Campus Hub");
        setSize(DEFAULT_SIZE);
        setMinimumSize(MIN_SIZE);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        // Layout Setup
        setLayout(new BorderLayout());

        // Build Header Bar
        add(createHeaderPanel(), BorderLayout.NORTH);

        // Build Sidebar Navigation & Main Workspace
        JPanel centerContainer = new JPanel(new BorderLayout());

        // CardLayout Panel for Switching Views
        cardLayout = new CardLayout();
        mainContentPanel = new JPanel(cardLayout);

        centerContainer.add(createSidebarPanel(), BorderLayout.WEST);

        // Add Tabs
        mainContentPanel.add(createMapPanel(), "MAP");
        mainContentPanel.add(createNewsPanel(), "NEWS");
        mainContentPanel.add(createOfficesPanel(), "OFFICES");
        mainContentPanel.add(createCalendarPanel(), "CALENDAR");
        mainContentPanel.add(createRulesPanel(), "RULES");

        centerContainer.add(mainContentPanel, BorderLayout.CENTER);
        add(centerContainer, BorderLayout.CENTER);

        // Load Initial Map Data
        loadFloorRooms(1);

        // Apply initial lunch-time 16:9 check and start Clock Timer
        updateLunchAspectRatio(LocalTime.now());
        initClock();
    }

    // ==========================================
    // 0. SMALL UI HELPERS
    // ==========================================

    /** Creates a button that really shows our theme colors on every look and feel (incl. Windows). */
    private JButton createStyledButton(String text, Color bg, Color fg, int fontSize) {
        JButton btn = new JButton(text);
        btn.setUI(new BasicButtonUI());
        btn.setOpaque(true);
        btn.setContentAreaFilled(true);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFont(new Font("SansSerif", Font.BOLD, fontSize));
        btn.setFocusPainted(false);
        btn.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private static String ordinal(int n) {
        return switch (n) {
            case 1 -> n + "st";
            case 2 -> n + "nd";
            case 3 -> n + "rd";
            default -> n + "th";
        };
    }

    private void styleTable(JTable table) {
        table.setRowHeight(28);
        table.setFont(new Font("SansSerif", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));
        table.getTableHeader().setBackground(CDM_BLUE);
        table.getTableHeader().setForeground(Color.WHITE);
        table.setSelectionBackground(CDM_LIGHT_YELLOW);
        table.setSelectionForeground(CDM_DARK_BLUE);
    }

    // ==========================================
    // 1. HEADER PANEL
    // ==========================================
    private JPanel createHeaderPanel() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(CDM_BLUE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 4, 0, CDM_YELLOW),
                new EmptyBorder(10, 15, 10, 15)
        ));

        // Left Branding Info
        JPanel leftBrand = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        leftBrand.setOpaque(false);

        JLabel logoIcon = new JLabel("🎓");
        logoIcon.setFont(new Font("Segoe UI Emoji", Font.BOLD, 26));

        JPanel titleBox = new JPanel(new GridLayout(2, 1));
        titleBox.setOpaque(false);

        JLabel titleLabel = new JLabel("COLEGIO DE MUNTINLUPA");
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        titleLabel.setForeground(Color.WHITE);

        JLabel subLabel = new JLabel("Posadas Ave, Sucat, Muntinlupa City • Connected Campus Buildings A & B");
        subLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        subLabel.setForeground(new Color(220, 235, 252));

        titleBox.add(titleLabel);
        titleBox.add(subLabel);

        leftBrand.add(logoIcon);
        leftBrand.add(titleBox);

        // Right Clock & Controls
        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        rightControls.setOpaque(false);

        JPanel clockBox = new JPanel(new GridLayout(2, 1));
        clockBox.setOpaque(false);

        clockLabel = new JLabel("--:--:-- --", SwingConstants.RIGHT);
        clockLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        clockLabel.setForeground(CDM_YELLOW);

        dateLabel = new JLabel("---, -- ----", SwingConstants.RIGHT);
        dateLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        dateLabel.setForeground(Color.WHITE);

        clockBox.add(clockLabel);
        clockBox.add(dateLabel);

        // Sound Toggle Button
        JButton soundBtn = createStyledButton("🔊 Sound ON", CDM_DARK_BLUE, CDM_YELLOW, 11);
        soundBtn.addActionListener(e -> {
            soundEnabled = !soundEnabled;
            soundBtn.setText(soundEnabled ? "🔊 Sound ON" : "🔇 Muted");
        });

        rightControls.add(clockBox);
        rightControls.add(soundBtn);

        header.add(leftBrand, BorderLayout.WEST);
        header.add(rightControls, BorderLayout.EAST);
        return header;
    }

    // ==========================================
    // 2. SIDEBAR NAVIGATION PANEL
    // ==========================================
    private JPanel createSidebarPanel() {
        JPanel sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBackground(Color.WHITE);
        sidebar.setPreferredSize(new Dimension(190, 0));
        sidebar.setBorder(new EmptyBorder(10, 10, 10, 10));

        String[] navItems = {
            "🗺️ Campus Layout",
            "📰 CDM News",
            "🏢 Office Hours",
            "📅 Calendar",
            "📜 Rules & Code"
        };
        String[] cardNames = {"MAP", "NEWS", "OFFICES", "CALENDAR", "RULES"};

        for (int i = 0; i < navItems.length; i++) {
            final String cardName = cardNames[i];
            JButton btn = createStyledButton(navItems[i], BTN_NEUTRAL, CDM_DARK_BLUE, 13);
            btn.setMaximumSize(new Dimension(170, 42));
            btn.setAlignmentX(Component.CENTER_ALIGNMENT);
            btn.setHorizontalAlignment(SwingConstants.LEFT);

            btn.addActionListener(e -> {
                playSynthSound(500, 80);
                cardLayout.show(mainContentPanel, cardName);
            });

            sidebar.add(btn);
            sidebar.add(Box.createRigidArea(new Dimension(0, 8)));
        }

        return sidebar;
    }

    // ==========================================
    // 3. MAP VIEW PANEL (CONNECTED BUILDINGS 1F-6F)
    // ==========================================
    private JPanel createMapPanel() {
        JPanel mapPanel = new JPanel(new BorderLayout());
        mapPanel.setBackground(BG_LIGHT);

        // Top Controls: Floor Selector & Directions
        JPanel mapControls = new JPanel(new BorderLayout(10, 0));
        mapControls.setBackground(Color.WHITE);
        mapControls.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(226, 232, 240)),
                new EmptyBorder(8, 12, 8, 12)
        ));

        // Floor Buttons (1F to 6F)
        JPanel floorBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        floorBox.setOpaque(false);
        JLabel floorTitle = new JLabel("Floor Level: ");
        floorTitle.setFont(new Font("SansSerif", Font.BOLD, 12));
        floorTitle.setForeground(CDM_DARK_BLUE);
        floorBox.add(floorTitle);

        for (int f = 1; f <= 6; f++) {
            final int floorNum = f;
            JButton fBtn = createStyledButton(f + "F" + (f > 4 ? " (Bldg B)" : ""),
                    f == 1 ? CDM_BLUE : BTN_NEUTRAL,
                    f == 1 ? Color.WHITE : CDM_DARK_BLUE, 11);
            fBtn.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));

            fBtn.addActionListener(e -> {
                playSynthSound(440, 60);
                loadFloorRooms(floorNum);
                mapCanvas.repaint();
            });
            floorButtons.add(fBtn);
            floorBox.add(fBtn);
        }

        // Directions Selector
        JPanel routeBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        routeBox.setOpaque(false);

        startCombo = new JComboBox<>();
        endCombo = new JComboBox<>();
        startCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        endCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));

        JButton routeBtn = createStyledButton("🗺️ Get Route", CDM_BLUE, Color.WHITE, 11);
        routeBtn.addActionListener(e -> {
            String start = (String) startCombo.getSelectedItem();
            String end = (String) endCombo.getSelectedItem();
            if (start == null || end == null) {
                return;
            }
            playSynthSound(650, 150);
            selectedStartLocation = start;
            selectedEndLocation = end;
            if (start.equals(end)) {
                showRoute = false;
                selectedRoomInfoLabel.setText("Start and end are the same room. Pick two different rooms.");
            } else {
                showRoute = true;
                selectedRoomInfoLabel.setText("Route: " + selectedStartLocation + "  →  " + selectedEndLocation);
            }
            mapCanvas.repaint();
        });

        JButton resetBtn = createStyledButton("🔄 Reset", BTN_NEUTRAL, CDM_DARK_BLUE, 11);
        resetBtn.addActionListener(e -> {
            showRoute = false;
            selectedStartLocation = "";
            selectedEndLocation = "";
            selectedRoom = null;
            selectedRoomInfoLabel.setText("Click any room on the map to inspect details.");
            mapCanvas.repaint();
        });

        routeBox.add(new JLabel("Start:"));
        routeBox.add(startCombo);
        routeBox.add(new JLabel("End:"));
        routeBox.add(endCombo);
        routeBox.add(routeBtn);
        routeBox.add(resetBtn);

        mapControls.add(floorBox, BorderLayout.WEST);
        mapControls.add(routeBox, BorderLayout.EAST);

        mapPanel.add(mapControls, BorderLayout.NORTH);

        // Custom Canvas for Drawing the Buildings
        mapCanvas = new CampusMapCanvas();
        mapPanel.add(mapCanvas, BorderLayout.CENTER);

        // Bottom Info Bar
        JPanel bottomBar = new JPanel(new BorderLayout());
        bottomBar.setBackground(Color.WHITE);
        bottomBar.setBorder(new EmptyBorder(8, 12, 8, 12));

        floorBadgeLabel = new JLabel("Showing: 1st Floor Plan", SwingConstants.LEFT);
        floorBadgeLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        floorBadgeLabel.setForeground(CDM_BLUE);

        selectedRoomInfoLabel = new JLabel("Click any room on the map to inspect details.", SwingConstants.RIGHT);
        selectedRoomInfoLabel.setFont(new Font("SansSerif", Font.ITALIC, 11));
        selectedRoomInfoLabel.setForeground(Color.DARK_GRAY);

        bottomBar.add(floorBadgeLabel, BorderLayout.WEST);
        bottomBar.add(selectedRoomInfoLabel, BorderLayout.EAST);
        mapPanel.add(bottomBar, BorderLayout.SOUTH);

        return mapPanel;
    }

    // ==========================================
    // 4. NEWS & ANNOUNCEMENTS PANEL
    // ==========================================
    private JPanel createNewsPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        JLabel title = new JLabel("📰 Colegio de Muntinlupa News & Bulletins");
        title.setFont(new Font("SansSerif", Font.BOLD, 16));
        title.setForeground(CDM_DARK_BLUE);
        panel.add(title, BorderLayout.NORTH);

        JPanel listPanel = new JPanel();
        listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
        listPanel.setBackground(BG_LIGHT);

        String[][] newsData = {
            {"CHED Regional Accreditation Review", "Nov 02, 2026", "Colegio de Muntinlupa undergoes scheduled CHED accreditation review for engineering degree programs.", "IMPORTANT"},
            {"2026 Mid-Semester Examination Schedule", "Oct 28, 2026", "Exam room assignments and schedules for Building A & B lecture halls are now posted.", "SCHEDULE"},
            {"Annual Engineering & Tech Innovation Expo", "Oct 15, 2026", "Join student research presentations and prototype showcases at the Building B Grand Auditorium.", "EVENTS"},
            {"Scholarship Validation Notice", "Sep 30, 2026", "Muntinlupa City local scholarship application validation extended until the end of the month.", "NOTICE"}
        };

        for (String[] n : newsData) {
            JPanel card = new JPanel(new BorderLayout(5, 5));
            card.setBackground(Color.WHITE);
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                    new EmptyBorder(10, 12, 10, 12)
            ));
            card.setMaximumSize(new Dimension(850, 100));

            JPanel topRow = new JPanel(new BorderLayout());
            topRow.setOpaque(false);

            JLabel tag = new JLabel(" " + n[3] + " ");
            tag.setOpaque(true);
            tag.setBackground(CDM_YELLOW);
            tag.setForeground(CDM_DARK_BLUE);
            tag.setFont(new Font("SansSerif", Font.BOLD, 10));

            JLabel date = new JLabel(n[1]);
            date.setFont(new Font("SansSerif", Font.PLAIN, 11));
            date.setForeground(Color.GRAY);

            topRow.add(tag, BorderLayout.WEST);
            topRow.add(date, BorderLayout.EAST);

            JLabel newsTitle = new JLabel(n[0]);
            newsTitle.setFont(new Font("SansSerif", Font.BOLD, 13));
            newsTitle.setForeground(CDM_DARK_BLUE);

            JLabel newsDesc = new JLabel(n[2]);
            newsDesc.setFont(new Font("SansSerif", Font.PLAIN, 11));
            newsDesc.setForeground(Color.DARK_GRAY);

            card.add(topRow, BorderLayout.NORTH);
            card.add(newsTitle, BorderLayout.CENTER);
            card.add(newsDesc, BorderLayout.SOUTH);

            listPanel.add(card);
            listPanel.add(Box.createRigidArea(new Dimension(0, 10)));
        }

        JScrollPane scroll = new JScrollPane(listPanel);
        scroll.setBorder(null);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    // ==========================================
    // 5. OFFICE HOURS PANEL
    // ==========================================
    private JPanel createOfficesPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setOpaque(false);

        JLabel title = new JLabel("🏢 CDM University Offices & Availability");
        title.setFont(new Font("SansSerif", Font.BOLD, 16));
        title.setForeground(CDM_DARK_BLUE);

        JTextField searchField = new JTextField(15);
        searchField.setToolTipText("Search office...");
        searchField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                filterOfficeTable(searchField.getText());
            }
        });

        JPanel searchBox = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        searchBox.setOpaque(false);
        searchBox.add(new JLabel("Search Office: "));
        searchBox.add(searchField);

        topBar.add(title, BorderLayout.WEST);
        topBar.add(searchBox, BorderLayout.EAST);
        panel.add(topBar, BorderLayout.NORTH);

        // Office data (opening/closing times are used to compute the live status)
        offices.add(new OfficeInfo("Registrar's Office", "Building A - 1st Floor", LocalTime.of(8, 0), LocalTime.of(17, 0), "registrar@colegiodemuntinlupa.edu.ph"));
        offices.add(new OfficeInfo("Cashier & Finance Office", "Building B - 1st Floor", LocalTime.of(8, 0), LocalTime.of(16, 0), "finance@colegiodemuntinlupa.edu.ph"));
        offices.add(new OfficeInfo("Office of Student Affairs (OSAS)", "Building A - 2nd Floor", LocalTime.of(8, 0), LocalTime.of(17, 0), "osas@colegiodemuntinlupa.edu.ph"));
        offices.add(new OfficeInfo("Central Engineering Library", "Building A - 2nd Floor", LocalTime.of(7, 0), LocalTime.of(18, 0), "library@colegiodemuntinlupa.edu.ph"));
        offices.add(new OfficeInfo("Medical Clinic", "Building B - 1st Floor", LocalTime.of(8, 0), LocalTime.of(17, 0), "clinic@colegiodemuntinlupa.edu.ph"));

        // Table Model Setup (read-only cells)
        String[] cols = {"Office / Department", "Location", "Operating Hours", "Status", "Contact Email"};
        officeTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        LocalDateTime now = LocalDateTime.now();
        for (OfficeInfo o : offices) {
            officeTableModel.addRow(new Object[]{o.name, o.location, o.hoursText(), officeStatus(o, now), o.email});
        }

        JTable table = new JTable(officeTableModel);
        styleTable(table);

        // Enables the search box to filter the rows
        officeSorter = new TableRowSorter<>(officeTableModel);
        table.setRowSorter(officeSorter);

        // Color the status column (green = open, red = closed)
        table.getColumnModel().getColumn(3).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column);
                c.setFont(c.getFont().deriveFont(Font.BOLD));
                if (!isSelected) {
                    c.setForeground("Open Now".equals(value) ? new Color(22, 128, 61) : new Color(185, 28, 28));
                }
                return c;
            }
        });

        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    private void filterOfficeTable(String query) {
        if (officeSorter == null) {
            return;
        }
        if (query == null || query.trim().isEmpty()) {
            officeSorter.setRowFilter(null);
        } else {
            officeSorter.setRowFilter(RowFilter.regexFilter("(?i)" + Pattern.quote(query.trim())));
        }
    }

    private static String officeStatus(OfficeInfo office, LocalDateTime now) {
        DayOfWeek day = now.getDayOfWeek();
        boolean weekday = day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
        LocalTime t = now.toLocalTime();
        boolean open = weekday && !t.isBefore(office.open) && t.isBefore(office.close);
        return open ? "Open Now" : "Closed";
    }

    private void refreshOfficeStatuses(LocalDateTime now) {
        if (officeTableModel == null) {
            return;
        }
        for (int i = 0; i < offices.size(); i++) {
            String status = officeStatus(offices.get(i), now);
            if (!status.equals(officeTableModel.getValueAt(i, 3))) {
                officeTableModel.setValueAt(status, i, 3);
            }
        }
    }

    // ==========================================
    // 6. ACADEMIC CALENDAR PANEL
    // ==========================================
    private JPanel createCalendarPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setOpaque(false);

        JLabel title = new JLabel("📅 CDM Academic Calendar & Reminders");
        title.setFont(new Font("SansSerif", Font.BOLD, 16));
        title.setForeground(CDM_DARK_BLUE);

        JButton addBtn = createStyledButton("➕ Add Personal Reminder", CDM_BLUE, Color.WHITE, 11);

        addBtn.addActionListener(e -> {
            String eventName = JOptionPane.showInputDialog(this, "Enter event/reminder name:");
            if (eventName == null || eventName.trim().isEmpty()) {
                return; // cancelled or empty
            }
            String dateStr = JOptionPane.showInputDialog(this, "Enter date (e.g., Dec 05, 2026):");
            if (dateStr == null || dateStr.trim().isEmpty()) {
                return;
            }
            calendarTableModel.addRow(new Object[]{dateStr.trim(), eventName.trim(), "Personal", "User custom reminder"});
            playSynthSound(700, 100);
        });

        topBar.add(title, BorderLayout.WEST);
        topBar.add(addBtn, BorderLayout.EAST);
        panel.add(topBar, BorderLayout.NORTH);

        String[] cols = {"Date", "Event Title", "Category", "Description"};
        calendarTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        Object[][] calendarData = {
            {"Nov 15, 2026", "Midterm Examination Week", "Exam", "Comprehensive exams across all Engineering departments."},
            {"Nov 30, 2026", "Bonifacio Day (Regular Holiday)", "Holiday", "No classes and office operations suspended."},
            {"Dec 18, 2026", "Christmas Campus Assembly", "Event", "Annual holiday student celebration at Building B Auditorium."}
        };

        for (Object[] row : calendarData) {
            calendarTableModel.addRow(row);
        }

        JTable table = new JTable(calendarTableModel);
        styleTable(table);

        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    // ==========================================
    // 7. RULES & CODE OF CONDUCT PANEL
    // ==========================================
    private JPanel createRulesPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(15, 15, 15, 15));

        JLabel title = new JLabel("📜 CDM Campus Code of Conduct & Student Rules");
        title.setFont(new Font("SansSerif", Font.BOLD, 16));
        title.setForeground(CDM_DARK_BLUE);
        panel.add(title, BorderLayout.NORTH);

        JTextArea rulesText = new JTextArea();
        rulesText.setEditable(false);
        rulesText.setFont(new Font("Monospaced", Font.PLAIN, 12));
        rulesText.setText("""
            ====================================================================== 
                           COLEGIO DE MUNTINLUPA - STUDENT CODE OF CONDUCT
            ======================================================================

            1. CAMPUS DRESS CODE & ID POLICY:
               - Official CDM ID cards must be worn visibly around the neck at all times.
               - Sleeveless shirts, ripped jeans, and open-toed shoes are prohibited.

            2. ACADEMIC INTEGRITY:
               - Plagiarism, cheating during examinations, and unauthorized lab data
                 manipulation are subject to strict disciplinary sanctions.

            3. LABORATORY SAFETY REGULATIONS:
               - Closed shoes, protective goggles, and laboratory coats are compulsory inside
                 Electrical, Mechanical, and Civil Engineering laboratories.

            4. FACILITY CARE & CLEANLINESS:
               - Vandalism or unauthorized relocation of campus equipment is forbidden.
               - Maintain cleanliness across all lecture halls and the central atrium.
            """);
        rulesText.setCaretPosition(0);

        panel.add(new JScrollPane(rulesText), BorderLayout.CENTER);
        return panel;
    }

    // ==========================================
    // 8. CUSTOM JAVA 2D CAMPUS MAP CANVAS
    // ==========================================
    private class CampusMapCanvas extends JPanel {
        private static final long serialVersionUID = 1L;

        public CampusMapCanvas() {
            setBackground(new Color(241, 245, 249));
            setPreferredSize(new Dimension(MAP_WIDTH, MAP_HEIGHT));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    RoomData hit = roomAt(e.getPoint());
                    if (hit != null) {
                        playSynthSound(400, 50);
                        selectedRoom = hit;
                        selectedRoomInfoLabel.setText("Selected: " + hit.name + " (" + hit.subtitle + ")");
                        repaint();
                    }
                }
            });

            addMouseMotionListener(new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    setCursor(roomAt(e.getPoint()) != null
                            ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                            : Cursor.getDefaultCursor());
                }
            });
        }

        /** The map is drawn centered, so shift mouse coordinates by the same offset. */
        private int offsetX() {
            return Math.max(0, (getWidth() - MAP_WIDTH) / 2);
        }

        private RoomData roomAt(Point p) {
            Point mapPoint = new Point(p.x - offsetX(), p.y);
            for (RoomData r : currentFloorRooms) {
                if (r.bounds.contains(mapPoint)) {
                    return r;
                }
            }
            return null;
        }

        private void drawBuilding(Graphics2D g2, int x, String label, boolean active) {
            g2.setColor(active ? new Color(239, 246, 255) : new Color(226, 232, 240));
            g2.fillRoundRect(x, 30, 360, 440, 16, 16);
            g2.setColor(active ? CDM_BLUE : Color.GRAY);
            g2.setStroke(new BasicStroke(3));
            g2.drawRoundRect(x, 30, 360, 440, 16, 16);

            g2.fillRect(x, 30, 360, 30);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(label, x + (360 - fm.stringWidth(label)) / 2, 50);

            if (!active) {
                g2.setColor(Color.DARK_GRAY);
                g2.setFont(new Font("SansSerif", Font.ITALIC, 12));
                String msg = "Building A has no floor " + currentFloor;
                fm = g2.getFontMetrics();
                g2.drawString(msg, x + (360 - fm.stringWidth(msg)) / 2, 250);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

                // Draw Campus Grid Lines (full canvas)
                g2.setColor(new Color(226, 232, 240));
                for (int x = 0; x < getWidth(); x += 25) g2.drawLine(x, 0, x, getHeight());
                for (int y = 0; y < getHeight(); y += 25) g2.drawLine(0, y, getWidth(), y);

                // Center the buildings horizontally
                g2.translate(offsetX(), 0);

                // Building A (Left - Max 4 Floors) and Building B (Right - Max 6 Floors)
                drawBuilding(g2, 30, "BUILDING A (MAX 4 FLOORS)", currentFloor <= 4);
                drawBuilding(g2, 450, "BUILDING B (MAX 6 FLOORS)", true);

                // Draw the connection between buildings (Floors 1 to 4)
                if (currentFloor <= 4) {
                    g2.setColor(CDM_YELLOW);
                    g2.fillRect(390, 210, 60, 80);
                    g2.setColor(CDM_BLUE);
                    g2.setStroke(new BasicStroke(2));
                    g2.drawRect(390, 210, 60, 80);
                    g2.setFont(new Font("SansSerif", Font.BOLD, 9));
                    if (currentFloor == 1) {
                        g2.drawString("GROUND", 400, 245);
                        g2.drawString("PASSAGE", 397, 260);
                    } else {
                        g2.drawString("CONNECTED", 393, 245);
                        g2.drawString("BRIDGE", 400, 260);
                    }
                }

                // Draw Rooms for Current Floor
                for (RoomData room : currentFloorRooms) {
                    boolean isSelected = room == selectedRoom;
                    g2.setColor(room.bgColor);
                    g2.fill(room.bounds);

                    g2.setColor(isSelected ? CDM_YELLOW : CDM_BLUE);
                    g2.setStroke(new BasicStroke(isSelected ? 3.5f : 1.5f));
                    g2.draw(room.bounds);

                    g2.setColor(CDM_DARK_BLUE);
                    g2.setFont(new Font("SansSerif", Font.BOLD, 10));
                    g2.drawString(room.name, room.bounds.x + 6, room.bounds.y + 20);

                    g2.setColor(Color.GRAY);
                    g2.setFont(new Font("SansSerif", Font.PLAIN, 9));
                    g2.drawString(room.subtitle, room.bounds.x + 6, room.bounds.y + 34);
                }

                // Draw Route if Active (follows the corridor between the two chosen rooms)
                if (showRoute) {
                    RoomData start = findRoom(selectedStartLocation);
                    RoomData end = findRoom(selectedEndLocation);
                    if (start != null && end != null && start != end) {
                        Point a = centerOf(start.bounds);
                        Point b = centerOf(end.bounds);
                        int[] xs = {a.x, a.x, b.x, b.x};
                        int[] ys = {a.y, CORRIDOR_Y, CORRIDOR_Y, b.y};

                        g2.setColor(CDM_BLUE);
                        g2.setStroke(new BasicStroke(8, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        g2.drawPolyline(xs, ys, xs.length);

                        g2.setColor(CDM_YELLOW);
                        g2.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                                10, new float[]{10, 6}, 0));
                        g2.drawPolyline(xs, ys, xs.length);

                        g2.setColor(new Color(22, 163, 74));
                        g2.fillOval(a.x - 7, a.y - 7, 14, 14);
                        g2.setColor(new Color(220, 38, 38));
                        g2.fillOval(b.x - 7, b.y - 7, 14, 14);
                    }
                }
            } finally {
                g2.dispose();
            }
        }
    }

    private static Point centerOf(Rectangle r) {
        return new Point(r.x + r.width / 2, r.y + r.height / 2);
    }

    private RoomData findRoom(String name) {
        for (RoomData r : currentFloorRooms) {
            if (r.name.equals(name)) {
                return r;
            }
        }
        return null;
    }

    // Helper Data Class for Map Rooms
    private static class RoomData {
        final String name;
        final String subtitle;
        final Rectangle bounds;
        final Color bgColor;

        RoomData(String name, String subtitle, Rectangle bounds, Color bgColor) {
            this.name = name;
            this.subtitle = subtitle;
            this.bounds = bounds;
            this.bgColor = bgColor;
        }
    }

    // Helper Data Class for Offices
    private static class OfficeInfo {
        final String name;
        final String location;
        final LocalTime open;
        final LocalTime close;
        final String email;

        OfficeInfo(String name, String location, LocalTime open, LocalTime close, String email) {
            this.name = name;
            this.location = location;
            this.open = open;
            this.close = close;
            this.email = email;
        }

        String hoursText() {
            return open.format(HOURS_FORMAT) + " - " + close.format(HOURS_FORMAT);
        }
    }

    private void loadFloorRooms(int floor) {
        currentFloor = floor;
        currentFloorRooms.clear();

        // A route / selection only makes sense on the floor it was made on
        showRoute = false;
        selectedRoom = null;

        if (startCombo != null) startCombo.removeAllItems();
        if (endCombo != null) endCombo.removeAllItems();

        // Building A Rooms
        switch (floor) {
            case 1 -> {
                currentFloorRooms.add(new RoomData("Main Entrance Gate", "Building A", new Rectangle(140, 390, 140, 60), CDM_LIGHT_YELLOW));
                currentFloorRooms.add(new RoomData("Registrar Office", "Building A", new Rectangle(240, 310, 130, 60), new Color(254, 243, 199)));
                currentFloorRooms.add(new RoomData("School Canteen", "Building A", new Rectangle(50, 80, 160, 70), new Color(224, 231, 255)));
                currentFloorRooms.add(new RoomData("Faculty Room", "Building A", new Rectangle(220, 80, 150, 70), new Color(224, 231, 255)));
            }
            case 2 -> {
                currentFloorRooms.add(new RoomData("Central Library", "Building A", new Rectangle(50, 80, 250, 80), new Color(224, 231, 255)));
                currentFloorRooms.add(new RoomData("OSAS Guidance", "Building A", new Rectangle(220, 310, 150, 60), new Color(254, 243, 199)));
            }
            case 3 -> {
                currentFloorRooms.add(new RoomData("Computer Lab A", "Building A", new Rectangle(50, 80, 250, 80), new Color(204, 251, 241)));
            }
            case 4 -> {
                currentFloorRooms.add(new RoomData("Top Deck Hall", "Building A (Max Floor)", new Rectangle(50, 80, 250, 80), new Color(243, 232, 255)));
            }
            default -> { }
        }

        // Building B Rooms
        if (floor <= 4) {
            currentFloorRooms.add(new RoomData("Classroom B-" + floor + "01", "Building B", new Rectangle(470, 80, 140, 60), Color.WHITE));
            currentFloorRooms.add(new RoomData("Classroom B-" + floor + "02", "Building B", new Rectangle(630, 80, 140, 60), Color.WHITE));
        }
        if (floor == 5) {
            currentFloorRooms.add(new RoomData("Advanced AI & Data Hub", "Building B", new Rectangle(470, 80, 300, 80), new Color(204, 251, 241)));
        } else if (floor == 6) {
            currentFloorRooms.add(new RoomData("CDM Grand Auditorium", "Building B (Max Floor)", new Rectangle(470, 80, 300, 120), new Color(243, 232, 255)));
        }

        for (RoomData r : currentFloorRooms) {
            if (startCombo != null) startCombo.addItem(r.name);
            if (endCombo != null) endCombo.addItem(r.name);
        }
        // Default the destination to the last room so Start and End differ out of the box
        if (endCombo != null && endCombo.getItemCount() > 1) {
            endCombo.setSelectedIndex(endCombo.getItemCount() - 1);
        }

        // Refresh the floor buttons and labels
        for (int i = 0; i < floorButtons.size(); i++) {
            boolean active = (i + 1) == floor;
            floorButtons.get(i).setBackground(active ? CDM_BLUE : BTN_NEUTRAL);
            floorButtons.get(i).setForeground(active ? Color.WHITE : CDM_DARK_BLUE);
        }
        if (floorBadgeLabel != null) {
            floorBadgeLabel.setText("Showing: " + ordinal(floor) + " Floor Plan");
        }
        if (selectedRoomInfoLabel != null) {
            selectedRoomInfoLabel.setText("Click any room on the map to inspect details.");
        }
    }

    // ==========================================
    // 9. HELPER & AUDIO SYNTHESIS FUNCTIONS
    // ==========================================
    private boolean isLunchTime(LocalTime time) {
        return !time.isBefore(LUNCH_START) && time.isBefore(LUNCH_END);
    }

    private Dimension computeSixteenByNineSize() {
        Dimension min = getMinimumSize();
        int targetWidth = 1280;

        GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) {
            gc = GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getDefaultScreenDevice().getDefaultConfiguration();
        }
        Rectangle screenBounds = gc.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        int maxW = screenBounds.width - insets.left - insets.right - 40;
        int maxH = screenBounds.height - insets.top - insets.bottom - 40;

        // Shrink (keeping 16:9) if the screen is smaller than 1280x720
        int targetHeight = Math.round(targetWidth * 9f / 16f);
        if (targetWidth > maxW || targetHeight > maxH) {
            double scale = Math.min((double) maxW / targetWidth, (double) maxH / targetHeight);
            targetWidth = (int) Math.floor(targetWidth * scale);
        }

        // Never go below the minimum window height while staying 16:9
        int minWidthFor169 = (int) Math.ceil(min.height * 16.0 / 9.0);
        targetWidth = Math.max(targetWidth, Math.max(min.width, minWidthFor169));

        return new Dimension(targetWidth, Math.round(targetWidth * 9f / 16f));
    }

    private void updateLunchAspectRatio(LocalTime now) {
        boolean lunchNow = isLunchTime(now);
        if (lastLunchModeState != null && lastLunchModeState == lunchNow) {
            return;
        }
        lastLunchModeState = lunchNow;

        // Don't fight the user if the window is maximized
        if ((getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0) {
            return;
        }

        setSize(lunchNow ? computeSixteenByNineSize() : DEFAULT_SIZE);
        setLocationRelativeTo(null);
        revalidate();
    }

    private void initClock() {
        Runnable tick = () -> {
            LocalDateTime now = LocalDateTime.now();
            clockLabel.setText(now.format(CLOCK_FORMAT));
            dateLabel.setText(now.format(DATE_FORMAT));
            refreshOfficeStatuses(now);
            updateLunchAspectRatio(now.toLocalTime());
        };
        tick.run(); // show the time immediately instead of waiting 1 second
        javax.swing.Timer timer = new javax.swing.Timer(1000, e -> tick.run());
        timer.start();
    }

    private void playSynthSound(int freq, int durationMs) {
        if (!soundEnabled) return;
        Thread t = new Thread(() -> {
            float sampleRate = 44100f;
            int length = (int) (sampleRate * (durationMs / 1000.0));
            byte[] buf = new byte[length];
            int fade = Math.min(length / 2, (int) (sampleRate * 0.01)); // 10 ms fade avoids clicks
            for (int i = 0; i < length; i++) {
                double angle = i / (sampleRate / freq) * 2.0 * Math.PI;
                double envelope = 1.0;
                if (fade > 0) {
                    if (i < fade) envelope = (double) i / fade;
                    else if (i > length - fade) envelope = (double) (length - i) / fade;
                }
                buf[i] = (byte) (Math.sin(angle) * 80 * envelope);
            }
            AudioFormat format = new AudioFormat(sampleRate, 8, 1, true, true);
            try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
                line.open(format);
                line.start();
                line.write(buf, 0, buf.length);
                line.drain();
            } catch (LineUnavailableException | IllegalArgumentException ex) {
                // No audio device available - silently skip the sound effect.
            }
        }, "synth-sound");
        t.setDaemon(true);
        t.start();
    }
}
