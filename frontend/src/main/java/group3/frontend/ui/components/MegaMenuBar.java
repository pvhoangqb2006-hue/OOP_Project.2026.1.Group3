package group3.frontend.ui.components;

import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import group3.frontend.api.dto.CatalogDtos.Category;
import group3.frontend.domain.catalog.CatalogTaxonomyRegistry;
import group3.frontend.domain.catalog.StoreDepartment;
import group3.frontend.domain.catalog.TaxonomyModels.MenuColumn;
import group3.frontend.domain.catalog.TaxonomyModels.MenuEntry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

public final class MegaMenuBar {
  private final CatalogTaxonomyRegistry registry;
  private final BiConsumer<String, CatalogFilter> onSelectFilter;
  private final HBox navBar = new HBox(4);
  private final VBox dropdownPanel = new VBox();
  private final HBox columnsContainer = new HBox(44);
  private final PauseTransition closeDelay = new PauseTransition(Duration.millis(180));
  private final Map<StoreDepartment, Button> buttonsByDept = new LinkedHashMap<>();

  private List<Category> categories = List.of();
  private StoreDepartment hoveredDepartment;

  public MegaMenuBar(
      CatalogTaxonomyRegistry registry, BiConsumer<String, CatalogFilter> onSelectFilter) {
    this.registry = Objects.requireNonNull(registry, "registry");
    this.onSelectFilter = Objects.requireNonNull(onSelectFilter, "onSelectFilter");

    closeDelay.setOnFinished(event -> hideDropdown());

    for (StoreDepartment department : registry.departments()) {
      Button btn = createNavButton(department);
      buttonsByDept.put(department, btn);
      navBar.getChildren().add(btn);
    }

    navBar.setAlignment(Pos.CENTER);
    navBar.setOnMouseEntered(event -> closeDelay.stop());
    navBar.setOnMouseExited(event -> closeDelay.playFromStart());

    columnsContainer.setAlignment(Pos.TOP_CENTER);
    columnsContainer.setPadding(new Insets(24, 48, 28, 48));

    dropdownPanel.getChildren().add(columnsContainer);
    dropdownPanel.getStyleClass().add("mega-menu-panel");
    dropdownPanel.setVisible(false);
    dropdownPanel.setManaged(false);
    dropdownPanel.setMaxHeight(VBox.USE_PREF_SIZE);
    dropdownPanel.setOnMouseEntered(event -> closeDelay.stop());
    dropdownPanel.setOnMouseExited(event -> closeDelay.playFromStart());
  }

  public HBox navBar() {
    return navBar;
  }

  public VBox dropdownPanel() {
    return dropdownPanel;
  }

  public void setCategories(List<Category> categories) {
    this.categories = categories == null ? List.of() : List.copyOf(categories);
    if (dropdownPanel.isVisible() && hoveredDepartment != null) {
      populateDropdown(hoveredDepartment);
    }
  }

  public void hideDropdown() {
    closeDelay.stop();
    hoveredDepartment = null;
    dropdownPanel.setVisible(false);
    dropdownPanel.setManaged(false);
    clearHoverStyles();
  }

  private Button createNavButton(StoreDepartment department) {
    Button button = new Button(department.displayName());
    button.getStyleClass().add("mega-nav-button");
    if (department.isSaleAccent()) {
      button.getStyleClass().add("nav-sale");
    }
    button.setOnMouseEntered(
        event -> {
          closeDelay.stop();
          openDropdown(department, button);
        });
    button.setOnAction(
        event -> {
          hideDropdown();
          onSelectFilter.accept(
              department.displayName(), department.defaultFilter(categories));
        });
    return button;
  }

  private void openDropdown(StoreDepartment department, Button activeButton) {
    hoveredDepartment = department;
    clearHoverStyles();
    activeButton.getStyleClass().add("mega-nav-button-hover");
    populateDropdown(department);
    dropdownPanel.setVisible(true);
    dropdownPanel.setManaged(true);
  }

  private void clearHoverStyles() {
    for (Button button : buttonsByDept.values()) {
      button.getStyleClass().remove("mega-nav-button-hover");
    }
  }

  private void populateDropdown(StoreDepartment department) {
    columnsContainer.getChildren().clear();
    List<MenuColumn> columns = department.buildMegaMenu(categories);
    for (MenuColumn column : columns) {
      columnsContainer.getChildren().add(renderColumn(column));
    }
  }

  private VBox renderColumn(MenuColumn column) {
    Label heading = new Label(column.heading());
    heading.getStyleClass().add("mega-menu-heading");
    VBox box = new VBox(6);
    box.getChildren().add(heading);
    for (MenuEntry entry : column.entries()) {
      Button link = new Button(entry.label());
      link.getStyleClass().add("mega-menu-link");
      link.setOnAction(
          event -> {
            hideDropdown();
            onSelectFilter.accept(entry.label(), entry.filter());
          });
      box.getChildren().add(link);
    }
    box.setMinWidth(175);
    return box;
  }
}
