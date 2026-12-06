package com.github.madrigaleschat.devevents.eclipse.ui;

import com.github.madrigaleschat.devevents.eclipse.Activator;
import com.github.madrigaleschat.devevents.eclipse.DevEvents;
import com.github.madrigaleschat.devevents.eclipse.core.EventMode;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.HomeNetwork;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.eclipse.jface.preference.PreferencePage;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.TableEditor;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPreferencePage;

/** Window &gt; Preferences &gt; Dev Events. */
public final class DevEventsPreferencePage extends PreferencePage
    implements IWorkbenchPreferencePage {

  private static final String[] MODES = {"OFF", "REDACTED", "FULL"};

  private DevEvents devEvents;
  private Text brokerUrl;
  private Text username;
  private Text password;
  private Label passwordState;
  private Text topicPrefix;
  private Button includeHost;
  private Text hostLabel;
  private Text homeSubnet;
  private Button includeProject;
  private Button publishAutoBuilds;
  private final Map<EventType, Combo> modeCombos = new EnumMap<>(EventType.class);
  private boolean clearPassword;

  /** Creates the page. */
  public DevEventsPreferencePage() {
    setDescription(
        "Publish Eclipse activity as dev-events over MQTT. Every event is OFF until you enable"
            + " it. REDACTED leaves out optional fields such as file paths and branch names.");
  }

  /** Lets tests supply the service instead of the running plug-in's. */
  void setDevEvents(DevEvents devEvents) {
    this.devEvents = devEvents;
  }

  @Override
  public void init(IWorkbench workbench) {
    if (devEvents == null) {
      devEvents = Activator.getDefault().devEvents();
    }
  }

  @Override
  protected Control createContents(Composite parent) {
    Composite root = new Composite(parent, SWT.NONE);
    root.setLayout(new GridLayout(1, false));

    Group broker = group(root, "MQTT broker");
    brokerUrl = text(broker, "Broker URL:", SWT.NONE);
    username = text(broker, "Username:", SWT.NONE);
    password = text(broker, "Password:", SWT.PASSWORD);
    password.setMessage("Unchanged");
    new Label(broker, SWT.NONE);
    Composite passwordRow = new Composite(broker, SWT.NONE);
    passwordRow.setLayout(new GridLayout(2, false));
    passwordState = new Label(passwordRow, SWT.NONE);
    Button clear = new Button(passwordRow, SWT.PUSH);
    clear.setText("Clear password");
    clear.addListener(SWT.Selection, e -> requestPasswordClear());
    topicPrefix = text(broker, "Topic prefix:", SWT.NONE);

    Group privacy = group(root, "Privacy");
    includeHost = check(privacy, "Append the host label to the MQTT topic");
    hostLabel = text(privacy, "Host label (blank uses the machine name):", SWT.NONE);
    includeProject = check(privacy, "Include the project path as the event subject");
    homeSubnet = text(privacy, "Publish only on subnet (IPv4 CIDR, blank for any):", SWT.NONE);
    publishAutoBuilds = check(privacy, "Publish automatic workspace builds as tasks");

    Group events = group(root, "Events");
    Table table = new Table(events, SWT.BORDER | SWT.FULL_SELECTION);
    table.setHeaderVisible(true);
    table.setLinesVisible(true);
    GridData tableData = new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1);
    table.setLayoutData(tableData);
    TableColumn eventColumn = new TableColumn(table, SWT.NONE);
    eventColumn.setText("Event");
    eventColumn.setWidth(260);
    TableColumn modeColumn = new TableColumn(table, SWT.NONE);
    modeColumn.setText("Mode");
    modeColumn.setWidth(130);
    for (EventType type : EventType.values()) {
      TableItem item = new TableItem(table, SWT.NONE);
      item.setText(0, type.label());
      Combo combo = new Combo(table, SWT.READ_ONLY);
      combo.setItems(type.isRedactable() ? MODES : new String[] {"OFF", "FULL"});
      TableEditor editor = new TableEditor(table);
      editor.grabHorizontal = true;
      editor.setEditor(combo, item, 1);
      modeCombos.put(type, combo);
    }

    brokerUrl.addListener(SWT.Modify, e -> validate());
    homeSubnet.addListener(SWT.Modify, e -> validate());
    load(devEvents.settings());
    return root;
  }

  /** Marks the stored password for removal when the page is applied. */
  void requestPasswordClear() {
    clearPassword = true;
    password.setText("");
    passwordState.setText("Password will be cleared");
    passwordState.getParent().layout();
  }

  /** Enters a new password, as the user would by typing it. */
  void enterPassword(String value) {
    password.setText(value);
  }

  /** Fills the controls from settings. */
  void load(Settings settings) {
    brokerUrl.setText(settings.brokerUrl());
    username.setText(settings.username());
    topicPrefix.setText(settings.topicPrefix());
    includeHost.setSelection(settings.includeHost());
    hostLabel.setText(settings.hostLabel());
    includeProject.setSelection(settings.includeProject());
    homeSubnet.setText(settings.homeSubnet());
    publishAutoBuilds.setSelection(settings.publishAutoBuilds());
    for (Map.Entry<EventType, Combo> entry : modeCombos.entrySet()) {
      EventMode mode = settings.mode(entry.getKey());
      Combo combo = entry.getValue();
      int index = combo.indexOf(mode.name());
      combo.select(index < 0 ? combo.indexOf("FULL") : index);
    }
    passwordState.setText(
        devEvents.store().hasPassword() ? "A password is stored" : "No password is stored");
    validate();
  }

  /** Settings as currently entered. */
  Settings current() {
    Settings base = devEvents.settings();
    Map<EventType, EventMode> modes = new EnumMap<>(EventType.class);
    for (Map.Entry<EventType, Combo> entry : modeCombos.entrySet()) {
      modes.put(entry.getKey(), EventMode.parse(entry.getValue().getText()));
    }
    return new Settings(
        brokerUrl.getText().trim(),
        username.getText().trim(),
        base.clientId(),
        topicPrefix.getText().trim(),
        includeHost.getSelection(),
        hostLabel.getText().trim(),
        homeSubnet.getText().trim(),
        includeProject.getSelection(),
        publishAutoBuilds.getSelection(),
        modes);
  }

  private void validate() {
    Optional<String> error = Settings.validateBrokerUrl(brokerUrl.getText().trim());
    if (error.isEmpty() && !HomeNetwork.isValid(homeSubnet.getText())) {
      error = Optional.of("Home subnet must be an IPv4 CIDR such as 192.168.1.0/24");
    }
    setErrorMessage(error.orElse(null));
    setValid(error.isEmpty());
  }

  @Override
  public boolean performOk() {
    devEvents.store().save(current());
    if (!password.getText().isEmpty()) {
      if (!devEvents.store().setPassword(password.getText())) {
        setErrorMessage("Secure storage refused the password; it was not saved");
        return false;
      }
    } else if (clearPassword) {
      devEvents.store().clearPassword();
    }
    password.setText("");
    clearPassword = false;
    devEvents.reload();
    return true;
  }

  @Override
  protected void performDefaults() {
    load(Settings.defaults(devEvents.settings().clientId()));
    super.performDefaults();
  }

  private static Group group(Composite parent, String title) {
    Group group = new Group(parent, SWT.NONE);
    group.setText(title);
    group.setLayout(new GridLayout(2, false));
    group.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, false));
    return group;
  }

  private static Text text(Composite parent, String label, int style) {
    new Label(parent, SWT.NONE).setText(label);
    Text text = new Text(parent, SWT.BORDER | style);
    text.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    return text;
  }

  private static Button check(Composite parent, String label) {
    Button button = new Button(parent, SWT.CHECK);
    button.setText(label);
    button.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
    return button;
  }
}
