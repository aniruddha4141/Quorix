package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.security.PasswordGeneratorService.Options;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.event.EventTarget;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.List;

/**
 * Cryptographic Password Generator screen matching password_generator/code.html.
 */
public class PasswordGeneratorController {

    @FXML private Label generatedOutputLabel;
    @FXML private Button regenerateIconBtn;
    @FXML private Button copyBtn;
    @FXML private HBox strengthBarHost;
    @FXML private Label strengthFeedbackLabel;

    @FXML private Label lengthValueLabel;
    @FXML private Slider lengthSlider;

    @FXML private HBox upperRow;
    @FXML private HBox lowerRow;
    @FXML private HBox numberRow;
    @FXML private HBox symbolRow;
    @FXML private HBox ambiguousRow;

    @FXML private CheckBox upperCheck;
    @FXML private CheckBox lowerCheck;
    @FXML private CheckBox numberCheck;
    @FXML private CheckBox symbolCheck;
    @FXML private CheckBox ambiguousCheck;

    @FXML private Button saveAsCredentialBtn;
    @FXML private Button generateBtn;

    private NavigationManager navigation;
    private AppContext context;
    private final List<Region> strengthSegments = new ArrayList<>();
    private int lastLength = -1;
    private boolean revertingCheckBox;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        regenerateIconBtn.setGraphic(IconFactory.createThemed("refresh", 20, "-pv-text"));
        regenerateIconBtn.setOnAction(e -> regenerate());

        copyBtn.setGraphic(IconFactory.createThemed("content_copy", 16, "-pv-on-primary-container"));
        copyBtn.setGraphicTextGap(8);
        copyBtn.setOnAction(e -> copyCurrentPassword());

        generateBtn.setGraphic(IconFactory.createThemed("autorenew", 16, "-pv-on-primary-container"));
        generateBtn.setGraphicTextGap(8);
        generateBtn.setOnAction(e -> regenerate());

        saveAsCredentialBtn.setGraphic(IconFactory.createThemed("add", 16, "-pv-text"));
        saveAsCredentialBtn.setGraphicTextGap(8);
        saveAsCredentialBtn.setOnAction(e -> navigation.openAddPassword(generatedOutputLabel.getText(), null));

        strengthBarHost.getChildren().setAll(UiComponents.createStrengthBarRow(strengthSegments));

        lastLength = (int) Math.round(lengthSlider.getValue());
        lengthValueLabel.setText(Integer.toString(lastLength));
        lengthSlider.valueProperty().addListener((obs, oldV, newV) -> {
            int len = (int) Math.round(newV.doubleValue());
            if (len == lastLength) {
                return;
            }
            lastLength = len;
            lengthValueLabel.setText(Integer.toString(len));
            regenerate();
        });

        bindRowToggle(upperRow, upperCheck, true);
        bindRowToggle(lowerRow, lowerCheck, true);
        bindRowToggle(numberRow, numberCheck, true);
        bindRowToggle(symbolRow, symbolCheck, true);
        bindRowToggle(ambiguousRow, ambiguousCheck, false);

        regenerate();
    }

    private void bindRowToggle(HBox row, CheckBox check, boolean enforceAtLeastOne) {
        row.setOnMouseClicked(e -> {
            if (!isTargetInside(e.getTarget(), check)) {
                check.setSelected(!check.isSelected());
            }
        });
        check.selectedProperty().addListener((obs, wasSelected, isNowSelected) -> {
            if (revertingCheckBox) {
                return;
            }
            if (enforceAtLeastOne && !isNowSelected && countActiveCharSets() == 0) {
                revertingCheckBox = true;
                try {
                    check.setSelected(true);
                } finally {
                    revertingCheckBox = false;
                }
                navigation.showToast("At least one character type must remain enabled", true);
                return;
            }
            regenerate();
        });
    }

    private static boolean isTargetInside(EventTarget target, Node container) {
        if (!(target instanceof Node node)) {
            return false;
        }
        while (node != null) {
            if (node == container) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private int countActiveCharSets() {
        int count = 0;
        if (upperCheck.isSelected()) count++;
        if (lowerCheck.isSelected()) count++;
        if (numberCheck.isSelected()) count++;
        if (symbolCheck.isSelected()) count++;
        return count;
    }

    private void regenerate() {
        int len = (int) Math.round(lengthSlider.getValue());
        Options options = new Options(
                len,
                upperCheck.isSelected(),
                lowerCheck.isSelected(),
                numberCheck.isSelected(),
                symbolCheck.isSelected(),
                ambiguousCheck.isSelected()
        );
        String pw = context.getPasswordGeneratorService().generate(options);
        generatedOutputLabel.setText(pw);

        PasswordStrengthAnalyzer.Assessment assessment = PasswordStrengthAnalyzer.analyze(pw);
        UiComponents.updateStrengthSegments(strengthSegments, strengthFeedbackLabel, assessment);
    }

    private void copyCurrentPassword() {
        String pw = generatedOutputLabel.getText();
        int clearSec = context.getSettingsService().getSettings().getClipboardClearSeconds();
        context.getClipboardService().copyText(pw, true, clearSec);
        String suffix = clearSec > 0 ? " — clears in " + clearSec + "s" : "";
        navigation.showToast("Generated password copied" + suffix, false);
    }
}
