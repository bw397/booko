package com.github.bw397.booko;

import com.github.bw397.booko.download.DownloadCandidate;
import com.github.bw397.booko.download.DownloadFinder;
import com.github.bw397.booko.download.DownloadManager;
import com.github.bw397.booko.download.DownloadSource;
import com.github.bw397.booko.download.GutenbergSource;
import com.github.bw397.booko.download.LibgenSource;
import com.github.bw397.booko.model.BookInfo;
import com.github.bw397.booko.model.ReaderProfile;
import com.github.bw397.booko.model.Recommendation;
import com.github.bw397.booko.service.BookSearch;
import com.github.bw397.booko.service.RecommendationService;
import com.github.bw397.booko.settings.JsonStore;
import com.github.bw397.booko.settings.Settings;
import com.github.bw397.booko.source.BookSource;
import com.github.bw397.booko.source.GoogleBooksSource;
import com.github.bw397.booko.source.OpenLibrarySource;
import com.github.bw397.booko.ui.DownloadsView;
import com.github.bw397.booko.ui.FindDownloadsView;
import com.github.bw397.booko.ui.PreferencesDialog;
import com.github.bw397.booko.ui.ProfileView;
import com.github.bw397.booko.ui.ResultsView;
import com.github.bw397.booko.ui.SearchView;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class App extends Application {

    private static final Logger LOG = Logger.getLogger(App.class.getName());

    private final JsonStore<ReaderProfile> profileStore = JsonStore.inUserHome("profile.json", ReaderProfile.class);
    private final JsonStore<Settings> settingsStore = JsonStore.inUserHome("settings.json", Settings.class);
    /** Every download source this build knows; preferences decide which are used. */
    private final List<DownloadSource> downloadSources = List.of(new GutenbergSource(), new LibgenSource());

    private RecommendationService recommender;
    private BookSearch bookSearch;
    /** Kept for the session, so ticked search results survive leaving and coming back. */
    private SearchView searchView;
    private volatile Settings settings;
    private DownloadManager downloads;
    private Stage stage;
    private final BorderPane root = new BorderPane();
    /** The suggestions or search screen the user last continued from, so later screens can go back to it. */
    private Node lastResults;
    /** The latest suggestions screen, for View → Suggestions. */
    private ResultsView suggestionsView;
    private Node lastFindDownloads;

    @Override
    public void init() {
        List<BookSource> sources = new ArrayList<>();
        sources.add(new OpenLibrarySource());
        GoogleBooksSource.fromEnvironment().ifPresent(sources::add);
        recommender = new RecommendationService(sources);
        bookSearch = new BookSearch(sources);
        settings = settingsStore.load().orElseGet(Settings::defaults);
        downloads = new DownloadManager(Platform::runLater, () -> settings.downloadPath());
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        root.setTop(menuBar());
        stage.setScene(new Scene(root, 1150, 700));
        stage.setTitle("Booko");
        showProfile(profileStore.load().orElse(null));
        stage.show();
    }

    @Override
    public void stop() {
        downloads.close();
    }

    private MenuBar menuBar() {
        MenuItem newSearch = new MenuItem("Reader profile…");
        newSearch.setOnAction(e -> showProfile(profileStore.load().orElse(null)));
        MenuItem prefs = new MenuItem("Preferences…");
        prefs.setAccelerator(KeyCombination.keyCombination("Shortcut+Comma"));
        prefs.setOnAction(e -> editPreferences());
        MenuItem quit = new MenuItem("Quit");
        quit.setAccelerator(KeyCombination.keyCombination("Shortcut+Q"));
        quit.setOnAction(e -> Platform.exit());
        Menu file = new Menu("Booko", null, newSearch, prefs, quit);

        MenuItem suggestions = new MenuItem("Suggestions");
        suggestions.setOnAction(e -> {
            if (suggestionsView != null) show(suggestionsView);
        });
        MenuItem dl = new MenuItem("Downloads");
        dl.setAccelerator(KeyCombination.keyCombination("Shortcut+J"));
        dl.setOnAction(e -> showDownloads());
        MenuItem search = new MenuItem("Search for a title…");
        search.setAccelerator(KeyCombination.keyCombination("Shortcut+F"));
        search.setOnAction(e -> showSearch());
        Menu view = new Menu("View", null, suggestions, search, dl);
        return new MenuBar(file, view);
    }

    private void show(Node screen) {
        root.setCenter(screen);
    }

    private void showProfile(ReaderProfile initial) {
        ProfileView form = new ProfileView(initial, this::findBooks, this::showSearch);
        StackPane wrapper = new StackPane(form);
        StackPane.setAlignment(form, Pos.TOP_CENTER);
        show(wrapper);
    }

    private void findBooks(ReaderProfile profile) {
        try {
            profileStore.save(profile);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Couldn't save profile", e);
        }

        ResultsView results = new ResultsView(
                () -> showProfile(profile),
                url -> getHostServices().showDocument(url),
                chosen -> findDownloads(chosen, suggestionsView));
        suggestionsView = results;
        show(results);

        Task<List<Recommendation>> task = new Task<>() {
            @Override
            protected List<Recommendation> call() throws Exception {
                return recommender.recommend(profile, this::updateMessage);
            }
        };
        task.messageProperty().addListener((obs, old, msg) -> results.showProgress(msg));
        task.setOnSucceeded(e -> results.showResults(task.getValue()));
        task.setOnFailed(e -> {
            LOG.log(Level.WARNING, "Recommendation failed", task.getException());
            results.showError("Couldn't fetch suggestions: " + task.getException().getMessage());
        });
        Thread.ofVirtual().name("recommend").start(task);
    }

    private void showSearch() {
        if (searchView == null) {
            searchView = new SearchView(
                    () -> showProfile(profileStore.load().orElse(null)),
                    url -> getHostServices().showDocument(url),
                    this::runSearch,
                    chosen -> findDownloads(chosen, searchView));
        }
        show(searchView);
        searchView.focusQuery();
    }

    private void runSearch(String query) {
        SearchView view = searchView;
        Task<List<Recommendation>> task = new Task<>() {
            @Override
            protected List<Recommendation> call() throws Exception {
                return bookSearch.search(query);
            }
        };
        view.showProgress("Searching for \"" + query + "\"…");
        task.setOnSucceeded(e -> view.showResults(task.getValue()));
        task.setOnFailed(e -> {
            LOG.log(Level.WARNING, "Search failed", task.getException());
            view.showError("Search failed: " + task.getException().getMessage());
        });
        Thread.ofVirtual().name("search").start(task);
    }

    /** @param from the screen the books were picked on; Back returns there */
    private void findDownloads(List<Recommendation> chosen, Node from) {
        lastResults = from;
        List<DownloadSource> enabled = downloadSources.stream().filter(s -> settings.isEnabled(s.id())).toList();
        if (enabled.isEmpty()) {
            Alert alert = new Alert(Alert.AlertType.INFORMATION,
                    "All download sources are turned off. Turn one on in Preferences.");
            alert.initOwner(stage);
            alert.setHeaderText(null);
            alert.showAndWait();
            editPreferences();
            return;
        }

        FindDownloadsView view = new FindDownloadsView(
                () -> show(lastResults),
                url -> getHostServices().showDocument(url),
                this::editPreferences,
                this::startDownloads);
        lastFindDownloads = view;
        show(view);

        List<BookInfo> books = chosen.stream().map(Recommendation::book).toList();
        DownloadFinder finder = new DownloadFinder(enabled, settings.preferredFormat());
        Task<DownloadFinder.Result> task = new Task<>() {
            @Override
            protected DownloadFinder.Result call() throws Exception {
                return finder.find(books, this::updateMessage);
            }
        };
        task.messageProperty().addListener((obs, old, msg) -> view.showProgress(msg));
        task.setOnSucceeded(e -> view.showResult(task.getValue()));
        task.setOnFailed(e -> {
            LOG.log(Level.WARNING, "Download search failed", task.getException());
            view.showError("Couldn't search for downloads: " + task.getException().getMessage());
        });
        Thread.ofVirtual().name("find-downloads").start(task);
    }

    private void startDownloads(List<DownloadCandidate> files) {
        files.forEach(downloads::add);
        showDownloads();
    }

    private void showDownloads() {
        Node back = lastFindDownloads != null ? lastFindDownloads : lastResults;
        show(new DownloadsView(downloads,
                () -> {
                    if (back != null) show(back);
                    else showProfile(profileStore.load().orElse(null));
                },
                () -> settings.downloadPath(),
                url -> getHostServices().showDocument(url)));
    }

    private void editPreferences() {
        new PreferencesDialog(stage, settings, downloadSources).showAndWait().ifPresent(updated -> {
            settings = updated;
            try {
                settingsStore.save(updated);
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Couldn't save settings", e);
            }
        });
    }

    public static void main(String[] args) {
        Application.launch(App.class, args);
    }
}
