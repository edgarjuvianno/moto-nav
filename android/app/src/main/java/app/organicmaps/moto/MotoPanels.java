package app.organicmaps.moto;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import app.organicmaps.MwmActivity;
import app.organicmaps.MwmApplication;
import app.organicmaps.sdk.Framework;
import app.organicmaps.sdk.bookmarks.data.Bookmark;
import app.organicmaps.sdk.bookmarks.data.BookmarkCategory;
import app.organicmaps.sdk.bookmarks.data.BookmarkManager;
import app.organicmaps.sdk.bookmarks.data.MapObject;
import app.organicmaps.sdk.routing.RouteMarkData;
import app.organicmaps.sdk.routing.RouteMarkType;
import app.organicmaps.sdk.routing.RoutingController;
import app.organicmaps.sdk.routing.RoutingInfo;
import app.organicmaps.sdk.search.SearchEngine;
import app.organicmaps.sdk.search.SearchListener;
import app.organicmaps.sdk.search.SearchResult;
import app.organicmaps.sdk.util.Language;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class MotoPanels implements SearchListener
{
  enum Mode
  {
    NONE,
    SEARCH,
    SAVED,
    PLACE,
    ROUTE
  }

  interface Host
  {
    @NonNull
    MotoColors colors();

    void onPanelModeChanged();

    void navigateToSaved(@NonNull MotoPlaces.Place place);

    void openMenu();

    void savePlace(@NonNull String title, double lat, double lon);
  }

  private static final String[][] CATEGORIES = {{"Fuel", "Gas station "}, {"Food", "Restaurant "},
                                                {"Parking", "Parking "}, {"ATM", "ATM "},
                                                {"Mosque", "Mosque "},   {"Hospital", "Hospital "},
                                                {"Pharmacy", "Pharmacy "}};
  private static final int MAX_RESULTS = 40;
  private static final int TITLE_SP = 20;
  private static final int BODY_SP = 16;
  private static final int SMALL_SP = 13;
  private static final int ROW_DP = 44;
  private static final int BUTTON_DP = 52;

  private final MwmActivity mActivity;
  private final Host mHost;
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  final FrameLayout mRoot;
  // Floats over the visible map; MotoBar places it beside the panel.
  final FrameLayout mPopup;
  // Header strip above map and panel while a menu screen (Bookmarks) is open.
  final LinearLayout mHeader;

  private Mode mMode = Mode.NONE;
  private Mode mExplicit = Mode.NONE;
  @Nullable
  private MapObject mPlace;
  private boolean mPickStop;
  private boolean mPickStart;
  private boolean mSavedTrips;
  // Trip planner and Bookmarks act as screens of the menu: back returns there, starting a ride stays on the map.
  private boolean mFromMenu;
  // Bookmarks screen: the place picked in the list, and a spot tapped on the map waiting to be saved.
  @Nullable
  private String mSelectedPlace;
  @Nullable
  private MapObject mSaveCandidate;
  // Trip planner screen: the trip picked in the list, its route previewed on the map.
  @Nullable
  private String mSelectedTrip;
  private static final String PIN_CATEGORY = "RYDNEX bookmarks";
  private long mPinCategory = -1;
  private boolean mPinsShown = true;
  // A saved ride shown from its stored line; it stops being a preview once anything builds a route.
  @Nullable
  private MotoTripPlans.Plan mPreview;
  private boolean mFromSearch;
  private boolean mLocalPlace;
  private boolean mResumeNav;

  @Nullable
  private EditText mQuery;
  @Nullable
  private LinearLayout mResults;
  @Nullable
  private TextView mStatus;
  private boolean mCategory;
  private long mSearchStamp;
  private boolean mListening = true;
  @Nullable
  private SearchResult[] mLastResults;
  private final Runnable mRunSearch = this::runSearch;
  private final Runnable mCloseBehindMenu = () -> {
    if (mMode != Mode.SAVED)
      return;
    if (mSavedTrips)
      cancelTripPreview();
    closeExplicit();
  };

  MotoPanels(@NonNull MwmActivity activity, @NonNull Host host)
  {
    mActivity = activity;
    mHost = host;
    mRoot = new FrameLayout(activity);
    mRoot.setClickable(true);
    mRoot.setVisibility(View.GONE);
    mPopup = new FrameLayout(activity);
    mPopup.setVisibility(View.GONE);
    mHeader = new LinearLayout(activity);
    mHeader.setOrientation(LinearLayout.HORIZONTAL);
    mHeader.setGravity(Gravity.CENTER_VERTICAL);
    mHeader.setVisibility(View.GONE);
    // Pins left over from a session that ended on the Bookmarks screen go once bookmarks are loaded.
    BookmarkManager.INSTANCE.addLoadingListener(new BookmarkManager.BookmarksLoadingListener() {
      @Override
      public void onBookmarksLoadingFinished()
      {
        updatePins();
      }
    });
    if (!BookmarkManager.INSTANCE.isAsyncBookmarksLoadingInProgress())
      mHandler.post(this::updatePins);
  }

  @NonNull
  Mode mode()
  {
    return mMode;
  }

  boolean isOpen()
  {
    return mMode != Mode.NONE;
  }

  void openSearch(@Nullable String query)
  {
    mExplicit = Mode.SEARCH;
    mPickStop = false;
    mPickStart = false;
    String q = query == null ? "" : query;
    sync();
    setQuery(q, !q.trim().isEmpty() && q.endsWith(" "));
  }

  void openAddStop()
  {
    RoutingController rc = RoutingController.get();
    if (rc.getEndPoint() == null || Framework.nativeIsRoutePointsLimitReached())
      return;
    mPickStop = true;
    mPickStart = false;
    mExplicit = Mode.SEARCH;
    sync();
    setQuery("", false);
  }

  // The menu opens trips and bookmarks separately, so the saved panel shows one kind at a time.
  void openSaved(boolean trips)
  {
    mHandler.removeCallbacks(mCloseBehindMenu);
    mSavedTrips = trips;
    mFromMenu = true;
    mSelectedPlace = null;
    mSaveCandidate = null;
    if (mMode != Mode.SAVED)
      mSelectedTrip = null;
    mExplicit = Mode.SAVED;
    boolean was = mMode == Mode.SAVED;
    sync();
    if (was)
    {
      render();
      mHost.onPanelModeChanged();
    }
  }

  void startPlanNamed(@NonNull String name)
  {
    for (MotoTripPlans.Plan plan : MotoTripPlans.load(mActivity))
      if (plan.name.equals(name))
      {
        startPlan(plan);
        return;
      }
  }

  void setPlace(@Nullable MapObject place)
  {
    if (isBookmarks())
    {
      onBookmarksMapTap(place);
      return;
    }
    // The trip planner list stays beside the map; a tapped spot opens nothing there.
    if (isTrips())
    {
      if (place != null)
        mActivity.closePlacePage();
      return;
    }
    if (mLocalPlace && place == null)
      return;
    mLocalPlace = false;
    mPlace = place;
    if (place == null)
      mFromSearch = false;
    sync();
  }

  void refresh()
  {
    RoutingController rc = RoutingController.get();
    if (mResumeNav && !rc.isPlanning())
      mResumeNav = false;
    sync();
    if (mMode == Mode.ROUTE)
      render();
    else if (isTrips())
      renderPopup();
  }

  boolean back()
  {
    switch (mMode)
    {
    case PLACE ->
    {
      closePlace();
      return true;
    }
    case SAVED ->
    {
      backFromSaved();
      return true;
    }
    case SEARCH ->
    {
      closeExplicit();
      return true;
    }
    default ->
    {
      return false;
    }
    }
  }

  void close()
  {
    if (mPlace != null)
      closePlace();
    closeExplicit();
  }

  private void closePlace()
  {
    if (mLocalPlace)
    {
      mLocalPlace = false;
      mPlace = null;
      sync();
    }
    else
      mActivity.closePlacePage();
  }

  private void backFromSaved()
  {
    if (!mFromMenu)
    {
      closeExplicit();
      return;
    }
    // The menu covers the map first, so the home screen doesn't flash between the two screens.
    mHost.openMenu();
    mHandler.postDelayed(mCloseBehindMenu, 600L);
  }

  private void closeExplicit()
  {
    mFromMenu = false;
    boolean wasSearch = mExplicit == Mode.SEARCH;
    mExplicit = Mode.NONE;
    mPickStop = false;
    mPickStart = false;
    mFromSearch = false;
    mSaveCandidate = null;
    if (wasSearch)
      stopSearch();
    sync();
  }

  private void sync()
  {
    RoutingController rc = RoutingController.get();
    Mode next;
    if (mPlace != null)
      next = Mode.PLACE;
    else if (mExplicit != Mode.NONE)
      next = mExplicit;
    else if (rc.isPlanning() && !rc.isNavigating())
      next = Mode.ROUTE;
    else
      next = Mode.NONE;
    if (next == mMode)
      return;
    Mode prev = mMode;
    mMode = next;
    if (prev == Mode.SEARCH && next != Mode.SEARCH)
      hideKeyboard();
    render();
    mHost.onPanelModeChanged();
  }

  private void render()
  {
    mRoot.removeAllViews();
    MotoColors c = mHost.colors();
    mRoot.setBackgroundColor(c.card);
    updatePins();
    renderPopup();
    renderHeader();
    if (mMode == Mode.NONE)
    {
      mRoot.setVisibility(View.GONE);
      return;
    }
    mRoot.setVisibility(View.VISIBLE);
    View content = switch (mMode)
    {
      case SEARCH -> buildSearch();
      case SAVED -> mSavedTrips ? buildSaved() : buildBookmarks();
      case PLACE -> buildPlace();
      case ROUTE -> buildRoute();
      default -> new View(mActivity);
    };
    mRoot.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                        ViewGroup.LayoutParams.MATCH_PARENT));
  }

  @NonNull
  private LinearLayout column()
  {
    LinearLayout col = new LinearLayout(mActivity);
    col.setOrientation(LinearLayout.VERTICAL);
    col.setPadding(dp(18), dp(14), dp(14), dp(14));
    return col;
  }

  @NonNull
  private LinearLayout header(@NonNull String title, @Nullable String sub, @NonNull Runnable onClose)
  {
    MotoColors c = mHost.colors();
    LinearLayout head = new LinearLayout(mActivity);
    head.setOrientation(LinearLayout.HORIZONTAL);
    head.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout texts = new LinearLayout(mActivity);
    texts.setOrientation(LinearLayout.VERTICAL);
    TextView t = text(TITLE_SP, true, c.text);
    t.setText(title);
    t.setMaxLines(2);
    t.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(t);
    if (sub != null && !sub.isEmpty())
    {
      TextView s = text(SMALL_SP + 1, false, c.textDim);
      s.setText(sub);
      s.setSingleLine(true);
      s.setEllipsize(TextUtils.TruncateAt.END);
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(3);
      texts.addView(s, lp);
    }
    head.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(dp(40), dp(40));
    xlp.leftMargin = dp(8);
    head.addView(closeButton(onClose), xlp);
    return head;
  }

  @NonNull
  private TextView closeButton(@NonNull Runnable onClose)
  {
    TextView x = text(17, false, mHost.colors().text);
    x.setText("✕");
    x.setGravity(Gravity.CENTER);
    x.setBackground(MotoColors.rounded(mHost.colors().surfaceHigh, dp(20)));
    x.setOnClickListener(v -> onClose.run());
    return x;
  }

  @NonNull
  private View buildSearch()
  {
    MotoColors c = mHost.colors();
    LinearLayout col = column();
    LinearLayout head = new LinearLayout(mActivity);
    head.setOrientation(LinearLayout.HORIZONTAL);
    head.setGravity(Gravity.CENTER_VERTICAL);
    if (mQuery == null)
    {
      mQuery = new EditText(mActivity);
      mQuery.setSingleLine(true);
      mQuery.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
      mQuery.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                           | EditorInfo.IME_FLAG_NO_FULLSCREEN);
      mQuery.setTextSize(TypedValue.COMPLEX_UNIT_SP, BODY_SP);
      mQuery.setPadding(dp(16), 0, dp(16), 0);
      mQuery.addTextChangedListener(new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after)
        {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count)
        {}

        @Override
        public void afterTextChanged(Editable s)
        {
          if (mListening)
          {
            mCategory = false;
            scheduleSearch();
          }
        }
      });
      mQuery.setOnEditorActionListener((v, actionId, event) -> {
        if (actionId == EditorInfo.IME_ACTION_SEARCH
            || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER))
        {
          hideKeyboard();
          return true;
        }
        return false;
      });
    }
    mQuery.setHint(mPickStart  ? "Where to start from"
                   : mPickStop ? "Add a stop on the way"
                               : "Search places or addresses");
    mQuery.setTextColor(c.text);
    mQuery.setHintTextColor(c.textDim);
    mQuery.setBackground(MotoColors.rounded(c.surfaceHigh, dp(22)));
    if (mQuery.getParent() instanceof ViewGroup parent)
      parent.removeView(mQuery);
    head.addView(mQuery, new LinearLayout.LayoutParams(0, dp(44), 1f));
    LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(dp(40), dp(40));
    xlp.leftMargin = dp(8);
    head.addView(closeButton(this::closeExplicit), xlp);
    col.addView(head);

    HorizontalScrollView chipScroll = new HorizontalScrollView(mActivity);
    chipScroll.setHorizontalScrollBarEnabled(false);
    LinearLayout chips = new LinearLayout(mActivity);
    chips.setOrientation(LinearLayout.HORIZONTAL);
    for (String[] cat : CATEGORIES)
    {
      TextView chip = text(SMALL_SP + 1, false, c.text);
      chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      chip.setText(cat[0]);
      chip.setGravity(Gravity.CENTER);
      chip.setPadding(dp(10), 0, dp(14), 0);
      android.graphics.drawable.GradientDrawable chipBg = new android.graphics.drawable.GradientDrawable();
      chipBg.setCornerRadius(dp(16));
      chipBg.setColor(c.card);
      chipBg.setStroke(Math.max(1, dp(1)), (c.textDim & 0x00FFFFFF) | 0x55000000);
      chip.setBackground(chipBg);
      int[] style = categoryStyle(cat[0]);
      android.graphics.drawable.Drawable icon = tinted(style[0], style[1]);
      if (icon != null)
      {
        icon.setBounds(0, 0, dp(22), dp(22));
        chip.setCompoundDrawables(icon, null, null, null);
        chip.setCompoundDrawablePadding(dp(6));
      }
      chip.setOnClickListener(v -> setQuery(cat[1], true));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
      lp.rightMargin = dp(6);
      chips.addView(chip, lp);
    }
    chipScroll.addView(chips);
    LinearLayout.LayoutParams clp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    clp.topMargin = dp(10);
    col.addView(chipScroll, clp);

    mStatus = text(SMALL_SP + 1, false, c.textDim);
    mStatus.setPadding(dp(4), 0, 0, 0);
    mStatus.setVisibility(View.GONE);
    LinearLayout.LayoutParams slp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    slp.topMargin = dp(10);
    col.addView(mStatus, slp);

    ScrollView scroll = new ScrollView(mActivity);
    mResults = new LinearLayout(mActivity);
    mResults.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(mResults, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                        ViewGroup.LayoutParams.WRAP_CONTENT));
    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    rlp.topMargin = dp(10);
    col.addView(scroll, rlp);
    renderResults();
    return col;
  }

  private void setQuery(@NonNull String query, boolean category)
  {
    if (mQuery == null)
      render();
    if (mQuery == null)
      return;
    mListening = false;
    mQuery.setText(category ? query.trim() : query);
    mQuery.setSelection(mQuery.getText().length());
    mListening = true;
    mCategory = category;
    if (query.trim().isEmpty())
    {
      mLastResults = null;
      SearchEngine.INSTANCE.cancel();
      renderResults();
      mQuery.requestFocus();
      mQuery.post(this::showKeyboard);
    }
    else
    {
      hideKeyboard();
      mHandler.removeCallbacks(mRunSearch);
      runSearch();
    }
  }

  private void scheduleSearch()
  {
    mHandler.removeCallbacks(mRunSearch);
    mHandler.postDelayed(mRunSearch, 350L);
  }

  private void runSearch()
  {
    if (mQuery == null || mMode != Mode.SEARCH)
      return;
    String text = mQuery.getText().toString();
    if (text.trim().isEmpty())
    {
      mLastResults = null;
      SearchEngine.INSTANCE.cancel();
      renderResults();
      return;
    }
    String query = mCategory ? text.trim() + " " : text;
    SearchEngine.INSTANCE.cancel();
    SearchEngine.INSTANCE.removeListener(this);
    SearchEngine.INSTANCE.addListener(this);
    Location loc = MwmApplication.from(mActivity).getLocationHelper().getSavedLocation();
    mSearchStamp = System.nanoTime();
    SearchEngine.INSTANCE.setQuery(query);
    boolean started = SearchEngine.INSTANCE.searchInteractive(
        query, mCategory, mCategory ? "en" : Language.getKeyboardLocale(mActivity), mSearchStamp, true, loc != null,
        loc != null ? loc.getLatitude() : 0, loc != null ? loc.getLongitude() : 0);
    setStatus(started ? "Searching…" : "Search unavailable");
  }

  private void setStatus(@NonNull String status)
  {
    if (mStatus == null)
      return;
    mStatus.setText(status);
    mStatus.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
  }

  private void stopSearch()
  {
    mHandler.removeCallbacks(mRunSearch);
    SearchEngine.INSTANCE.removeListener(this);
    SearchEngine.INSTANCE.cancel();
    mLastResults = null;
    mListening = false;
    if (mQuery != null)
      mQuery.setText("");
    mListening = true;
  }

  @Override
  public void onResultsUpdate(@NonNull SearchResult[] results, long timestamp)
  {
    if (timestamp != mSearchStamp)
      return;
    mLastResults = results;
    renderResults();
  }

  @Override
  public void onResultsEnd(long timestamp)
  {
    if (timestamp != mSearchStamp)
      return;
    setStatus(mLastResults == null || mLastResults.length == 0 ? "No places found" : "");
  }

  private void renderResults()
  {
    if (mResults == null)
      return;
    mResults.removeAllViews();
    String text = mQuery == null ? "" : mQuery.getText().toString().trim();
    if (text.isEmpty())
    {
      setStatus(mPickStop ? "Search a place to stop at on the way" : "");
      if (mPickStart)
        mResults.addView(row("My position", "Start from where you are", "", () -> {
          MapObject me = MwmApplication.from(mActivity).getLocationHelper().getMyPosition();
          if (me == null)
          {
            android.widget.Toast.makeText(mActivity, "Waiting for GPS", android.widget.Toast.LENGTH_SHORT).show();
            return;
          }
          closeExplicit();
          setStart(me);
        }), rowParams());
      return;
    }
    if (mLastResults == null)
      return;
    setStatus("");
    int n = 0;
    for (int i = 0; i < mLastResults.length && n < MAX_RESULTS; i++)
    {
      SearchResult r = mLastResults[i];
      if (r.type != SearchResult.TYPE_RESULT)
        continue;
      n++;
      final int index = i;
      String type = r.description == null ? "" : r.description.localizedFeatureType;
      String region = r.description == null ? "" : r.description.region;
      String dist = r.description == null || r.description.distance == null || !r.description.distance.isValid()
                      ? ""
                      : r.description.distance.toString(mActivity);
      String title = r.name == null || r.name.isEmpty() ? type : r.name;
      mResults.addView(resultRow(title, type, region, dist, n == 1, mCategory && n == 1, () -> onResult(r, index)));
    }
  }

  private void onResult(@NonNull SearchResult r, int index)
  {
    hideKeyboard();
    String type = r.description == null ? "" : r.description.localizedFeatureType;
    MapObject obj = MapObject.createMapObject(MapObject.SEARCH, r.name == null ? "" : r.name, type, r.lat, r.lon);
    if (mPickStart)
    {
      closeExplicit();
      setStart(obj);
      return;
    }
    if (mPickStop)
    {
      boolean navigating = RoutingController.get().isNavigating();
      RoutingController.get().addStop(obj);
      closeExplicit();
      mResumeNav = navigating;
      sync();
      return;
    }
    mFromSearch = true;
    SearchEngine.INSTANCE.selectResult(index);
    mHandler.postDelayed(() -> {
      if (mPlace == null && mMode == Mode.SEARCH && mFromSearch)
      {
        Framework.nativeSetViewportCenter(r.lat, r.lon, 16);
        setPlace(obj);
      }
    }, 700L);
  }

  @NonNull
  private View buildSaved()
  {
    MotoColors c = mHost.colors();
    LinearLayout col = column();
    List<MotoTripPlans.Plan> plans = MotoTripPlans.load(mActivity);
    ScrollView scroll = new ScrollView(mActivity);
    LinearLayout list = new LinearLayout(mActivity);
    list.setOrientation(LinearLayout.VERTICAL);
    for (MotoTripPlans.Plan plan : plans)
      list.addView(tripRow(plan, plan.name.equals(mSelectedTrip)), rowParams());
    if (plans.isEmpty())
    {
      TextView empty = text(BODY_SP, false, c.textDim);
      empty.setText("No saved trips yet");
      list.addView(empty);
    }
    scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.WRAP_CONTENT));
    col.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    return col;
  }

  @NonNull
  private View tripRow(@NonNull MotoTripPlans.Plan plan, boolean selected)
  {
    MotoColors c = mHost.colors();
    LinearLayout box = new LinearLayout(mActivity);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setPadding(dp(14), dp(9), dp(8), dp(9));
    android.graphics.drawable.GradientDrawable bg =
        MotoColors.rounded(selected ? (c.accent & 0x00FFFFFF) | 0x1F000000 : c.surfaceHigh, dp(14));
    if (selected)
      bg.setStroke(dp(2), c.accent);
    box.setBackground(bg);
    LinearLayout row = new LinearLayout(mActivity);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(38));
    LinearLayout texts = new LinearLayout(mActivity);
    texts.setOrientation(LinearLayout.VERTICAL);
    TextView t = text(BODY_SP, true, c.text);
    t.setText(plan.name);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(t);
    int stops = plan.stopCount();
    TextView s = text(SMALL_SP, false, c.textDim);
    s.setText((stops == 0 ? "" : stops + (stops == 1 ? " stop · " : " stops · ")) + "to " + plan.destination().title);
    s.setSingleLine(true);
    s.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams slp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    slp.topMargin = dp(2);
    texts.addView(s, slp);
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    if (plan.route != null)
    {
      TextView d = text(SMALL_SP + 1, true, c.accent);
      d.setText(formatDistance(plan.route.meters));
      d.setPadding(dp(10), 0, dp(6), 0);
      row.addView(d);
    }
    if (!selected)
      row.addView(trashButton(() -> confirmDeleteTrip(plan)), new LinearLayout.LayoutParams(dp(38), dp(38)));
    box.addView(row);
    if (selected)
    {
      LinearLayout actions = new LinearLayout(mActivity);
      actions.setOrientation(LinearLayout.HORIZONTAL);
      actions.setGravity(Gravity.CENTER_VERTICAL);
      LinearLayout go = new LinearLayout(mActivity);
      go.setGravity(Gravity.CENTER);
      go.setPadding(dp(14), 0, dp(16), 0);
      go.setBackground(MotoColors.rounded(c.accent, dp(10)));
      android.widget.ImageView nav = new android.widget.ImageView(mActivity);
      nav.setImageDrawable(tinted(app.organicmaps.R.drawable.ic_moto_navigate, c.onAccent));
      LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(17), dp(17));
      nlp.rightMargin = dp(7);
      go.addView(nav, nlp);
      TextView gl = text(15, true, c.onAccent);
      gl.setText("Start");
      go.addView(gl);
      go.setOnClickListener(v -> {
        closeExplicit();
        startNavigation();
      });
      actions.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
      TextView edit = text(15, true, c.text);
      edit.setText("Edit");
      edit.setGravity(Gravity.CENTER);
      edit.setPadding(dp(16), 0, dp(16), 0);
      edit.setBackground(MotoColors.rounded(c.card, dp(10)));
      edit.setOnClickListener(v -> closeExplicit());
      LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38));
      elp.leftMargin = dp(8);
      actions.addView(edit, elp);
      actions.addView(new View(mActivity), new LinearLayout.LayoutParams(0, 1, 1f));
      actions.addView(trashButton(() -> confirmDeleteTrip(plan)), new LinearLayout.LayoutParams(dp(38), dp(38)));
      LinearLayout.LayoutParams alp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      alp.topMargin = dp(8);
      box.addView(actions, alp);
    }
    box.setOnClickListener(v -> selectTrip(plan));
    return box;
  }

  @NonNull
  private View trashButton(@NonNull Runnable onClick)
  {
    MotoColors c = mHost.colors();
    android.widget.ImageView trash = new android.widget.ImageView(mActivity);
    trash.setImageDrawable(tinted(app.organicmaps.R.drawable.ic_delete, c.accent));
    trash.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
    trash.setPadding(dp(8), dp(8), dp(8), dp(8));
    trash.setBackground(MotoColors.rounded(c.card, dp(10)));
    trash.setOnClickListener(v -> onClick.run());
    return trash;
  }

  // Shows the whole route beside the list: the stored line when there is one, else it is built.
  private void selectTrip(@NonNull MotoTripPlans.Plan plan)
  {
    if (plan.name.equals(mSelectedTrip) && RoutingController.get().isPlanning())
      return;
    mSelectedTrip = plan.name;
    startPlan(plan);
    render();
  }

  private void cancelTripPreview()
  {
    mSelectedTrip = null;
    mPreview = null;
    RoutingController rc = RoutingController.get();
    if (rc.isPlanning())
      rc.cancel();
  }

  private void confirmDeleteTrip(@NonNull MotoTripPlans.Plan plan)
  {
    new android.app.AlertDialog.Builder(mActivity)
        .setMessage("Delete trip \"" + plan.name + "\"?")
        .setPositiveButton("Delete", (d, w) -> {
          MotoTripPlans.delete(mActivity, plan.name);
          if (plan.name.equals(mSelectedTrip))
            cancelTripPreview();
          render();
        })
        .setNegativeButton("Cancel", null)
        .show();
  }

  @Nullable
  private MotoTripPlans.Plan selectedTrip()
  {
    if (mSelectedTrip == null)
      return null;
    for (MotoTripPlans.Plan plan : MotoTripPlans.load(mActivity))
      if (plan.name.equals(mSelectedTrip))
        return plan;
    return null;
  }

  private boolean isTrips()
  {
    return mMode == Mode.SAVED && mSavedTrips;
  }

  private boolean isBookmarks()
  {
    return mMode == Mode.SAVED && !mSavedTrips;
  }

  // A full screen of its own: MotoBar hides the dock and shows mHeader.
  boolean isScreen()
  {
    return mMode == Mode.SAVED;
  }

  private void renderHeader()
  {
    mHeader.removeAllViews();
    if (!isScreen())
    {
      mHeader.setVisibility(View.GONE);
      return;
    }
    MotoColors c = mHost.colors();
    TextView back = text(14, true, c.text);
    back.setText("Back");
    back.setGravity(Gravity.CENTER);
    back.setPadding(dp(16), dp(10), dp(16), dp(10));
    back.setBackground(MotoColors.rounded(c.pill, dp(18)));
    back.setOnClickListener(v -> backFromSaved());
    mHeader.addView(back);
    TextView t = text(20, true, c.text);
    t.setText(mSavedTrips ? "Trip planner" : "Bookmarks");
    t.setPadding(dp(16), 0, 0, 0);
    mHeader.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    if (mSavedTrips)
    {
      TextView add = pill("+  New trip", true);
      add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
      add.setOnClickListener(v -> {
        cancelTripPreview();
        mFromMenu = false;
        openSearch(null);
      });
      mHeader.addView(add, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
    }
    else
    {
      TextView hint = text(SMALL_SP, false, c.textDim);
      hint.setText("Tap a spot on the map to save it");
      mHeader.addView(hint);
    }
    mHeader.setVisibility(View.VISIBLE);
  }

  @NonNull
  private View buildBookmarks()
  {
    MotoColors c = mHost.colors();
    LinearLayout col = column();
    List<MotoPlaces.Place> places = MotoPlaces.load(mActivity);
    ScrollView scroll = new ScrollView(mActivity);
    LinearLayout list = new LinearLayout(mActivity);
    list.setOrientation(LinearLayout.VERTICAL);
    Location loc = MwmApplication.from(mActivity).getLocationHelper().getSavedLocation();
    for (MotoPlaces.Place p : places)
      list.addView(bookmarkRow(p, distanceTo(loc, p.lat, p.lon), p.nickname.equals(mSelectedPlace)), rowParams());
    if (places.isEmpty())
    {
      TextView empty = text(BODY_SP, false, c.textDim);
      empty.setText("No bookmarks yet");
      list.addView(empty);
    }
    scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.WRAP_CONTENT));
    col.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    return col;
  }

  @NonNull
  private View bookmarkRow(@NonNull MotoPlaces.Place p, @NonNull String dist, boolean selected)
  {
    MotoColors c = mHost.colors();
    LinearLayout box = new LinearLayout(mActivity);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setPadding(dp(14), dp(9), dp(8), dp(9));
    android.graphics.drawable.GradientDrawable bg =
        MotoColors.rounded(selected ? (c.accent & 0x00FFFFFF) | 0x1F000000 : c.surfaceHigh, dp(14));
    if (selected)
      bg.setStroke(dp(2), c.accent);
    box.setBackground(bg);
    LinearLayout row = new LinearLayout(mActivity);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout texts = new LinearLayout(mActivity);
    texts.setOrientation(LinearLayout.VERTICAL);
    TextView t = text(BODY_SP, true, c.text);
    t.setText(p.nickname);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(t);
    String where = MotoPlaces.where(p);
    if (!where.isEmpty())
    {
      TextView s = text(SMALL_SP, false, c.textDim);
      s.setText(where);
      s.setSingleLine(true);
      s.setEllipsize(TextUtils.TruncateAt.END);
      LinearLayout.LayoutParams slp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      slp.topMargin = dp(2);
      texts.addView(s, slp);
    }
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    if (!dist.isEmpty())
    {
      TextView d = text(SMALL_SP + 1, true, c.accent);
      d.setText(dist);
      d.setPadding(dp(10), 0, dp(6), 0);
      row.addView(d);
    }
    android.widget.ImageView trash = new android.widget.ImageView(mActivity);
    trash.setImageDrawable(tinted(app.organicmaps.R.drawable.ic_delete, c.accent));
    trash.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
    trash.setPadding(dp(8), dp(8), dp(8), dp(8));
    trash.setBackground(MotoColors.rounded(c.card, dp(10)));
    trash.setOnClickListener(v -> confirmDeletePlace(p));
    row.addView(trash, new LinearLayout.LayoutParams(dp(38), dp(38)));
    box.addView(row);
    if (selected)
    {
      LinearLayout go = new LinearLayout(mActivity);
      go.setGravity(Gravity.CENTER);
      go.setBackground(MotoColors.rounded(c.accent, dp(10)));
      android.widget.ImageView nav = new android.widget.ImageView(mActivity);
      nav.setImageDrawable(tinted(app.organicmaps.R.drawable.ic_moto_navigate, c.onAccent));
      LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(17), dp(17));
      nlp.rightMargin = dp(7);
      go.addView(nav, nlp);
      TextView gl = text(15, true, c.onAccent);
      gl.setText("Navigate");
      go.addView(gl);
      go.setOnClickListener(v -> {
        closeExplicit();
        mHost.navigateToSaved(p);
      });
      LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
      glp.topMargin = dp(8);
      glp.rightMargin = dp(6);
      box.addView(go, glp);
    }
    box.setOnClickListener(v -> selectPlace(p));
    return box;
  }

  private void selectPlace(@NonNull MotoPlaces.Place p)
  {
    mSelectedPlace = p.nickname;
    mSaveCandidate = null;
    Framework.nativeZoomToPoint(p.lat, p.lon, 16, true);
    render();
  }

  private void confirmDeletePlace(@NonNull MotoPlaces.Place p)
  {
    new android.app.AlertDialog.Builder(mActivity)
        .setMessage("Delete bookmark \"" + p.nickname + "\"?")
        .setPositiveButton("Delete", (d, w) -> {
          MotoPlaces.remove(mActivity, p);
          if (p.nickname.equals(mSelectedPlace))
            mSelectedPlace = null;
          render();
        })
        .setNegativeButton("Cancel", null)
        .show();
  }

  // On the bookmarks screen a map tap picks one of its pins or offers to save the tapped spot.
  private void onBookmarksMapTap(@Nullable MapObject place)
  {
    mSaveCandidate = null;
    if (place instanceof Bookmark b && b.getCategoryId() == mPinCategory)
    {
      MotoPlaces.Place nearest = null;
      float best = Float.MAX_VALUE;
      float[] out = new float[1];
      for (MotoPlaces.Place p : MotoPlaces.load(mActivity))
      {
        Location.distanceBetween(b.getLat(), b.getLon(), p.lat, p.lon, out);
        if (out[0] < best)
        {
          best = out[0];
          nearest = p;
        }
      }
      if (nearest != null)
        mSelectedPlace = nearest.nickname;
      render();
      return;
    }
    mSaveCandidate = place;
    renderPopup();
  }

  private void renderPopup()
  {
    mPopup.removeAllViews();
    if (isTrips())
    {
      renderTripChip();
      return;
    }
    MapObject p = mSaveCandidate;
    if (p == null || !isBookmarks())
    {
      mPopup.setVisibility(View.GONE);
      return;
    }
    MotoColors c = mHost.colors();
    // A POI's own name, else the street: a type like "Building" is no name to say later.
    // An unnamed feature is titled by its type and has no subtitle.
    String name = p.getTitle();
    String sub = p.getSubtitle();
    if (name == null || name.isEmpty() || sub == null || sub.isEmpty())
      name = MotoPlaces.spotName(p.getLat(), p.getLon());
    LinearLayout card = new LinearLayout(mActivity);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(dp(14), dp(12), dp(14), dp(12));
    card.setBackground(MotoColors.rounded(c.card, dp(16)));
    card.setElevation(dp(8));
    card.setClickable(true);
    TextView t = text(BODY_SP, true, c.text);
    t.setText(name.isEmpty() ? "Selected spot" : name);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    card.addView(t);
    Location loc = MwmApplication.from(mActivity).getLocationHelper().getSavedLocation();
    String dist = distanceTo(loc, p.getLat(), p.getLon());
    if (!dist.isEmpty())
    {
      TextView d = text(SMALL_SP, false, c.textDim);
      d.setText(dist + " from you");
      LinearLayout.LayoutParams dlp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      dlp.topMargin = dp(3);
      card.addView(d, dlp);
    }
    EditText input = new EditText(mActivity);
    input.setSingleLine(true);
    input.setText(name);
    input.setHint("Name you will say, e.g. office");
    input.setSelectAllOnFocus(true);
    input.setTextColor(c.text);
    input.setHintTextColor(c.textDim);
    input.setTextSize(TypedValue.COMPLEX_UNIT_SP, BODY_SP - 1);
    input.setImeOptions(EditorInfo.IME_ACTION_DONE);
    input.setPadding(dp(10), dp(8), dp(10), dp(8));
    input.setBackground(MotoColors.rounded(c.surfaceHigh, dp(10)));
    LinearLayout.LayoutParams ilp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    ilp.topMargin = dp(8);
    card.addView(input, ilp);
    LinearLayout buttons = new LinearLayout(mActivity);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    TextView cancel = pill("Cancel", false);
    cancel.setOnClickListener(v -> {
      mSaveCandidate = null;
      mActivity.closePlacePage();
      renderPopup();
    });
    buttons.addView(cancel, new LinearLayout.LayoutParams(0, dp(40), 1f));
    TextView save = pill("★ Save bookmark", true);
    final String title = name;
    Runnable doSave = () -> {
      String nick = input.getText().toString().trim();
      if (nick.isEmpty())
        return;
      InputMethodManager imm = (InputMethodManager) mActivity.getSystemService(Context.INPUT_METHOD_SERVICE);
      if (imm != null)
        imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
      MotoPlaces.add(mActivity, new MotoPlaces.Place(nick, title, p.getLat(), p.getLon()));
      mSelectedPlace = nick;
      mSaveCandidate = null;
      mActivity.closePlacePage();
      render();
    };
    save.setOnClickListener(v -> doSave.run());
    input.setOnEditorActionListener((v, action, e) -> {
      doSave.run();
      return true;
    });
    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(40), 2f);
    slp.leftMargin = dp(8);
    buttons.addView(save, slp);
    LinearLayout.LayoutParams blp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    blp.topMargin = dp(10);
    card.addView(buttons, blp);
    mPopup.addView(card, new FrameLayout.LayoutParams(dp(280), ViewGroup.LayoutParams.WRAP_CONTENT,
                                                      Gravity.TOP | Gravity.CENTER_HORIZONTAL));
    mPopup.setVisibility(View.VISIBLE);
  }

  // Length, ride time and stops of the previewed trip in the map's corner, or that its route is still building.
  private void renderTripChip()
  {
    MotoTripPlans.Plan plan = selectedTrip();
    RoutingController rc = RoutingController.get();
    if (plan == null || !rc.isPlanning())
    {
      mPopup.setVisibility(View.GONE);
      return;
    }
    MotoColors c = mHost.colors();
    LinearLayout chip = new LinearLayout(mActivity);
    chip.setOrientation(LinearLayout.HORIZONTAL);
    chip.setGravity(Gravity.CENTER_VERTICAL);
    chip.setPadding(dp(12), dp(8), dp(14), dp(8));
    chip.setBackground(MotoColors.rounded(c.card, dp(14)));
    chip.setElevation(dp(4));
    RoutingInfo info = rc.isBuilt() ? rc.getCachedRoutingInfo() : null;
    MotoTripPlans.SavedRoute saved = previewRoute();
    TextView big = text(BODY_SP, true, c.text);
    TextView rest = text(BODY_SP, false, c.text);
    int stops = plan.stopCount();
    String stopText = stops == 0 ? "" : " · " + stops + (stops == 1 ? " stop" : " stops");
    if (saved != null || info != null)
    {
      big.setText(saved != null ? formatDistance(saved.meters) : info.distToTarget.toString(mActivity));
      rest.setText(" · " + formatDuration(saved != null ? saved.seconds : info.totalTimeInSeconds) + " ride" + stopText);
    }
    else if (rc.isBuilding() || rc.getBuildState() == RoutingController.BuildState.NONE)
    {
      android.widget.ProgressBar spin = new android.widget.ProgressBar(mActivity);
      spin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(c.accent));
      LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(18), dp(18));
      plp.rightMargin = dp(8);
      chip.addView(spin, plp);
      rest.setText("Finding route…");
    }
    else
      rest.setText("No route");
    chip.addView(big);
    chip.addView(rest);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
    lp.setMargins(dp(10), dp(10), dp(10), 0);
    mPopup.addView(chip, lp);
    mPopup.setVisibility(View.VISIBLE);
  }

  // Bookmarks live in MotoPlaces; while their screen is open they are mirrored as pins in a hidden core category.
  private void updatePins()
  {
    boolean show = isBookmarks();
    if (!show && !mPinsShown)
      return;
    BookmarkManager bm = BookmarkManager.INSTANCE;
    if (bm.isAsyncBookmarksLoadingInProgress())
      return;
    if (mPinCategory < 0)
    {
      for (BookmarkCategory cat : bm.getCategories())
        if (PIN_CATEGORY.equals(cat.getName()))
          mPinCategory = cat.getId();
      if (mPinCategory < 0)
      {
        if (!show)
        {
          mPinsShown = false;
          return;
        }
        mPinCategory = bm.createCategory(PIN_CATEGORY);
      }
    }
    List<MotoPlaces.Place> places = show ? MotoPlaces.load(mActivity) : java.util.Collections.emptyList();
    String[] names = new String[places.size()];
    double[] lats = new double[places.size()];
    double[] lons = new double[places.size()];
    int selected = -1;
    for (int i = 0; i < places.size(); i++)
    {
      MotoPlaces.Place p = places.get(i);
      names[i] = p.nickname;
      lats[i] = p.lat;
      lons[i] = p.lon;
      if (p.nickname.equals(mSelectedPlace))
        selected = i;
    }
    bm.replaceCategoryPins(mPinCategory, names, lats, lons, selected);
    mPinsShown = show;
  }

  @NonNull
  private TextView pill(@NonNull String label, boolean primary)
  {
    MotoColors c = mHost.colors();
    TextView b = text(15, true, primary ? c.onAccent : c.text);
    b.setText(label);
    b.setGravity(Gravity.CENTER);
    b.setPadding(dp(16), 0, dp(16), 0);
    b.setBackground(MotoColors.rounded(primary ? c.accent : c.surfaceHigh, dp(12)));
    return b;
  }

  @NonNull
  private View buildPlace()
  {
    MotoColors c = mHost.colors();
    MapObject p = mPlace;
    LinearLayout col = column();
    if (p == null)
      return col;
    String title = p.getTitle();
    String type = p.getSubtitle();
    if (title == null || title.isEmpty())
      title = type == null || type.isEmpty() ? "Selected place" : type;
    col.addView(header(title, type != null && !type.equals(title) ? type : null, this::closePlace));

    ScrollView scroll = new ScrollView(mActivity);
    LinearLayout body = new LinearLayout(mActivity);
    body.setOrientation(LinearLayout.VERTICAL);
    Location loc = MwmApplication.from(mActivity).getLocationHelper().getSavedLocation();
    String dist = distanceTo(loc, p.getLat(), p.getLon());
    if (!dist.isEmpty())
    {
      TextView d = text(TITLE_SP + 2, true, c.accent);
      d.setText(dist);
      body.addView(d);
    }
    String address = p.getAddress();
    if (address != null && !address.isEmpty())
    {
      TextView a = text(BODY_SP - 1, false, c.text);
      a.setText(address);
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(6);
      body.addView(a, lp);
    }
    scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.WRAP_CONTENT));
    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    slp.topMargin = dp(12);
    col.addView(scroll, slp);

    RoutingController rc = RoutingController.get();
    boolean navigating = rc.isNavigating();
    boolean planning = rc.isPlanning() || navigating;
    final String placeTitle = title;
    LinearLayout buttons = new LinearLayout(mActivity);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    if (!navigating)
    {
      TextView save = button("☆ Save", false);
      save.setOnClickListener(v -> mHost.savePlace(placeTitle, p.getLat(), p.getLon()));
      buttons.addView(save, new LinearLayout.LayoutParams(0, dp(BUTTON_DP), 1f));
    }
    TextView go = button(planning ? "Add stop" : "Start", true);
    go.setOnClickListener(v -> {
      mFromSearch = false;
      mExplicit = Mode.NONE;
      mPickStop = false;
      stopSearch();
      if (planning)
      {
        mResumeNav = navigating;
        rc.addStop(p);
        closePlace();
      }
      else
        mActivity.startLocationToPoint(p);
    });
    LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, dp(BUTTON_DP), 2f);
    if (!navigating)
      glp.leftMargin = dp(8);
    buttons.addView(go, glp);
    LinearLayout.LayoutParams blp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    blp.topMargin = dp(10);
    col.addView(buttons, blp);
    return col;
  }

  @NonNull
  private View buildRoute()
  {
    MotoColors c = mHost.colors();
    RoutingController rc = RoutingController.get();
    LinearLayout col = column();

    String big;
    String small;
    RoutingInfo info = rc.isBuilt() ? rc.getCachedRoutingInfo() : null;
    MotoTripPlans.SavedRoute saved = previewRoute();
    boolean ready = info != null || saved != null;
    if (saved != null)
    {
      big = formatDuration(saved.seconds) + "  ·  " + formatDistance(saved.meters);
      small = "Arrive " + new SimpleDateFormat("HH:mm", Locale.getDefault())
                              .format(new Date(System.currentTimeMillis() + saved.seconds * 1000L));
    }
    else if (info != null)
    {
      big = formatDuration(info.totalTimeInSeconds) + "  ·  " + info.distToTarget.toString(mActivity);
      small = "Arrive " + new SimpleDateFormat("HH:mm", Locale.getDefault())
                              .format(new Date(System.currentTimeMillis() + info.totalTimeInSeconds * 1000L));
    }
    else if (rc.isBuilding())
    {
      big = "Finding route…";
      small = null;
    }
    else
    {
      big = "No route";
      small = "Try another destination";
    }
    col.addView(header(big, small, () -> {
      mPreview = null;
      rc.cancel();
    }));

    LinearLayout card = new LinearLayout(mActivity);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(dp(14), dp(2), dp(4), dp(2));
    card.setBackground(MotoColors.rounded(c.surfaceHigh, dp(16)));
    RouteMarkData[] points = Framework.nativeGetRoutePoints();
    if (points != null)
    {
      int count = points.length;
      // Rows must sit at their route position: dragging maps a card child index straight to a route point index.
      RouteMarkData[] ordered = points.clone();
      java.util.Arrays.sort(ordered, java.util.Comparator.comparingInt(m -> routeIndex(m, count)));
      for (RouteMarkData m : ordered)
      {
        int index = routeIndex(m, count);
        String label = m.mPointType == RouteMarkType.Start    ? "From"
                     : m.mPointType == RouteMarkType.Finish ? "To"
                                                            : "Stop";
        String name = m.mIsMyPosition ? "My position" : m.mTitle == null || m.mTitle.isEmpty() ? "Point" : m.mTitle;
        Runnable remove = null;
        if (m.mPointType == RouteMarkType.Intermediate)
        {
          final int idx = m.mIntermediateIndex;
          remove = () -> {
            Framework.nativeRemoveRoutePoint(RouteMarkType.Intermediate, idx);
            RoutingController.get().checkAndBuildRoute();
            render();
          };
        }
        // Only stops and the destination can be reordered; the ride always begins at the start point.
        boolean movable = m.mPointType != RouteMarkType.Start && count > 2;
        Runnable change = m.mPointType == RouteMarkType.Start ? this::pickStart : null;
        card.addView(stopRow(label, name, movable ? dragHandle(card, index, count - 1) : null, remove, change),
                     new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ROW_DP)));
      }
    }
    if (rc.getStartPoint() != null && rc.getEndPoint() != null && !Framework.nativeIsRoutePointsLimitReached())
      card.addView(stopRow("+", "Add stop", null, () -> {
        mPickStop = true;
        mExplicit = Mode.SEARCH;
        sync();
        setQuery("", false);
      }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ROW_DP)));
    ScrollView scroll = new ScrollView(mActivity);
    scroll.addView(card, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.WRAP_CONTENT));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    lp.topMargin = dp(12);
    col.addView(scroll, lp);

    LinearLayout buttons = new LinearLayout(mActivity);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    TextView save = button("☆ Save trip", false);
    // A trip is only worth keeping once the router has proven it can be ridden.
    save.setEnabled(ready);
    save.setAlpha(ready ? 1f : 0.4f);
    save.setOnClickListener(v -> {
      if (RoutingController.get().isBuilt() || previewRoute() != null)
        askPlanName();
    });
    buttons.addView(save, new LinearLayout.LayoutParams(0, dp(BUTTON_DP), 1f));
    TextView start = button(mResumeNav ? "Continue" : "Start", true);
    start.setEnabled(ready);
    start.setAlpha(ready ? 1f : 0.4f);
    start.setOnClickListener(v -> {
      if (RoutingController.get().isBuilt() || previewRoute() != null)
        startNavigation();
    });
    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(BUTTON_DP), 1.4f);
    slp.leftMargin = dp(8);
    buttons.addView(start, slp);
    LinearLayout.LayoutParams blp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    blp.topMargin = dp(10);
    col.addView(buttons, blp);
    return col;
  }

  private static int routeIndex(@NonNull RouteMarkData m, int count)
  {
    if (m.mPointType == RouteMarkType.Start)
      return 0;
    if (m.mPointType == RouteMarkType.Finish)
      return count - 1;
    return m.mIntermediateIndex + 1;
  }

  private void movePoint(int from, int to)
  {
    Framework.nativeMoveRoutePoint(from, to);
    RoutingController.get().checkAndBuildRoute();
    render();
  }

  // Drag a stop row by its handle, like reordering stops in other map apps; the route is rebuilt once on release.
  @SuppressLint("ClickableViewAccessibility")
  @NonNull
  private View.OnTouchListener dragHandle(@NonNull LinearLayout card, int from, int last)
  {
    return new View.OnTouchListener() {
      private float mDownY;
      private int mTarget;

      @Override
      public boolean onTouch(View v, MotionEvent e)
      {
        View row = card.getChildAt(from);
        int h = row.getHeight();
        switch (e.getActionMasked())
        {
        case MotionEvent.ACTION_DOWN ->
        {
          mDownY = e.getRawY();
          mTarget = from;
          v.getParent().requestDisallowInterceptTouchEvent(true);
          row.setBackground(MotoColors.rounded(mHost.colors().card, dp(12)));
          row.setElevation(dp(6));
          return true;
        }
        case MotionEvent.ACTION_MOVE ->
        {
          float dy = e.getRawY() - mDownY;
          row.setTranslationY(Math.max((1 - from) * h, Math.min((last - from) * h, dy)));
          int target = Math.max(1, Math.min(last, from + Math.round(dy / h)));
          if (target != mTarget)
          {
            mTarget = target;
            for (int i = 1; i <= last; i++)
            {
              if (i == from)
                continue;
              float shift = 0;
              if (from < target && i > from && i <= target)
                shift = -h;
              else if (from > target && i >= target && i < from)
                shift = h;
              card.getChildAt(i).animate().translationY(shift).setDuration(120).start();
            }
          }
          return true;
        }
        case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
        {
          for (int i = 1; i <= last; i++)
          {
            View other = card.getChildAt(i);
            other.animate().cancel();
            other.setTranslationY(0);
          }
          row.setElevation(0);
          row.setBackground(null);
          if (e.getActionMasked() == MotionEvent.ACTION_UP && mTarget != from)
            movePoint(from, mTarget);
          return true;
        }
        default ->
        {
          return false;
        }
        }
      }
    };
  }

  private void askPlanName()
  {
    RouteMarkData[] points = Framework.nativeGetRoutePoints();
    List<MotoTripPlans.Waypoint> waypoints = points == null ? List.of() : MotoTripPlans.waypointsFrom(points);
    if (waypoints.isEmpty())
      return;
    MotoTripPlans.Waypoint start = MotoTripPlans.startFrom(points, startTitle(points));
    MotoTripPlans.SavedRoute route = currentRoute();
    EditText input = new EditText(mActivity);
    input.setSingleLine(true);
    input.setHint("Trip name");
    input.setText(waypoints.get(waypoints.size() - 1).title);
    input.setSelectAllOnFocus(true);
    FrameLayout box = new FrameLayout(mActivity);
    box.setPadding(dp(24), dp(8), dp(24), 0);
    box.addView(input);
    new android.app.AlertDialog.Builder(mActivity)
        .setTitle("Save trip")
        .setMessage("Find it in Menu › Trip planner.")
        .setView(box)
        .setPositiveButton("Save", (d, w) -> {
          String name = input.getText().toString().trim();
          if (name.isEmpty())
            return;
          MotoTripPlans.add(mActivity, new MotoTripPlans.Plan(name, start, waypoints, route));
          android.widget.Toast.makeText(mActivity, "Saved trip \"" + name + "\"", android.widget.Toast.LENGTH_SHORT)
              .show();
        })
        .setNegativeButton("Cancel", null)
        .show();
  }

  private void startPlan(@NonNull MotoTripPlans.Plan plan)
  {
    List<MapObject> stops = new java.util.ArrayList<>();
    for (int i = 0; i < plan.waypoints.size() - 1; i++)
      stops.add(toMapObject(plan.waypoints.get(i)));
    mPreview = plan.start != null && plan.route != null ? plan : null;
    mActivity.startMotoPlan(plan.start == null ? null : toMapObject(plan.start), stops,
                            toMapObject(plan.destination()), plan.route == null ? null : plan.route.line);
  }

  // The saved route on screen, while no build has replaced it and it still belongs to the planned destination.
  @Nullable
  private MotoTripPlans.SavedRoute previewRoute()
  {
    MotoTripPlans.Plan plan = mPreview;
    RoutingController rc = RoutingController.get();
    MapObject end = rc.getEndPoint();
    if (plan == null || plan.route == null || rc.getBuildState() != RoutingController.BuildState.NONE || end == null)
      return null;
    MotoTripPlans.Waypoint dest = plan.destination();
    if (Math.abs(end.getLat() - dest.lat) > 1e-6 || Math.abs(end.getLon() - dest.lon) > 1e-6)
      return null;
    return plan.route;
  }

  // The route to store with a saved ride: the built one, or the saved line still shown unchanged.
  @Nullable
  private MotoTripPlans.SavedRoute currentRoute()
  {
    RoutingController rc = RoutingController.get();
    RoutingInfo info = rc.isBuilt() ? rc.getCachedRoutingInfo() : null;
    double[] line = info == null ? null : Framework.nativeGetRouteLine();
    if (line != null && line.length >= 4)
      return MotoTripPlans.savedRoute(line, info.totalTimeInSeconds);
    return previewRoute();
  }

  @NonNull
  private static String formatDistance(double meters)
  {
    if (meters < 1000)
      return Math.round(meters / 10) * 10 + " m";
    if (meters < 10000)
      return String.format(Locale.US, "%.1f km", meters / 1000);
    return Math.round(meters / 1000) + " km";
  }

  // "My position" means nothing once saved, so a start taken from GPS is named after its address.
  @NonNull
  private static String startTitle(@NonNull RouteMarkData[] points)
  {
    for (RouteMarkData p : points)
      if (p.mPointType == RouteMarkType.Start && p.mIsMyPosition)
      {
        String address = Framework.nativeGetAddress(p.mLat, p.mLon);
        return address == null || address.isEmpty() ? "Saved start" : address;
      }
    return "Saved start";
  }

  private void pickStart()
  {
    mPickStart = true;
    mPickStop = false;
    mExplicit = Mode.SEARCH;
    sync();
    setQuery("", false);
  }

  private void setStart(@NonNull MapObject start)
  {
    // RoutingController.setStartPoint() drops every stop, so only the start mark is replaced.
    Framework.nativeReplaceRoutePoint(start.getTitle(), start.getSubtitle(), RouteMarkType.Start, 0,
                                      start.isMyPosition(), start.getLat(), start.getLon());
    RoutingController.get().checkAndBuildRoute();
  }

  // Turn-by-turn guidance only runs from the rider's position, so a planned start is swapped for it on Start.
  private void startNavigation()
  {
    RoutingController rc = RoutingController.get();
    MapObject start = rc.getStartPoint();
    boolean preview = previewRoute() != null;
    if (start != null && start.isMyPosition() && preview)
    {
      // Only the saved line is on screen; guidance needs a built route.
      mPreview = null;
      mResumeNav = false;
      rc.requestMotoAutoStart();
      rc.checkAndBuildRoute();
      render();
      return;
    }
    if (start == null || start.isMyPosition())
    {
      mResumeNav = false;
      rc.start();
      return;
    }
    MapObject me = MwmApplication.from(mActivity).getLocationHelper().getMyPosition();
    if (me == null)
    {
      android.widget.Toast.makeText(mActivity, "Waiting for GPS", android.widget.Toast.LENGTH_SHORT).show();
      return;
    }
    android.widget.Toast.makeText(mActivity, "Routing from your position", android.widget.Toast.LENGTH_SHORT).show();
    mPreview = null;
    mResumeNav = false;
    rc.requestMotoAutoStart();
    setStart(me);
    render();
  }

  @NonNull
  private static MapObject toMapObject(@NonNull MotoTripPlans.Waypoint w)
  {
    return MapObject.createMapObject(MapObject.SEARCH, w.title, "", w.lat, w.lon);
  }

  @NonNull
  private View stopRow(@NonNull String label, @NonNull String name, @Nullable Runnable remove,
                       @Nullable Runnable onClick)
  {
    return stopRow(label, name, null, remove, onClick);
  }

  @NonNull
  private View stopRow(@NonNull String label, @NonNull String name, @Nullable View.OnTouchListener drag,
                       @Nullable Runnable remove, @Nullable Runnable onClick)
  {
    MotoColors c = mHost.colors();
    LinearLayout row = new LinearLayout(mActivity);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    TextView l = text(SMALL_SP - 1, true, onClick != null ? c.accent : c.textDim);
    l.setText(label.toUpperCase(Locale.ROOT));
    row.addView(l, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT));
    TextView n = text(BODY_SP, true, onClick != null ? c.accent : c.text);
    n.setText(name);
    n.setSingleLine(true);
    n.setEllipsize(TextUtils.TruncateAt.END);
    row.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    if (remove != null)
    {
      TextView x = text(BODY_SP, false, c.textDim);
      x.setText("✕");
      x.setGravity(Gravity.CENTER);
      x.setOnClickListener(v -> remove.run());
      row.addView(x, new LinearLayout.LayoutParams(dp(40), dp(40)));
    }
    if (drag != null)
    {
      TextView handle = text(BODY_SP + 4, false, c.textDim);
      handle.setText("≡");
      handle.setGravity(Gravity.CENTER);
      handle.setOnTouchListener(drag);
      row.addView(handle, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT));
    }
    if (onClick != null)
      row.setOnClickListener(v -> onClick.run());
    return row;
  }

  @NonNull
  private View row(@NonNull String title, @NonNull String sub, @NonNull String right, @NonNull Runnable action)
  {
    MotoColors c = mHost.colors();
    LinearLayout row = new LinearLayout(mActivity);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(14), dp(9), dp(14), dp(9));
    row.setBackground(MotoColors.rounded(c.surfaceHigh, dp(14)));
    LinearLayout texts = new LinearLayout(mActivity);
    texts.setOrientation(LinearLayout.VERTICAL);
    TextView t = text(BODY_SP, true, c.text);
    t.setText(title);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(t);
    if (!sub.isEmpty())
    {
      TextView s = text(SMALL_SP, false, c.textDim);
      s.setText(sub);
      s.setSingleLine(true);
      s.setEllipsize(TextUtils.TruncateAt.END);
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(2);
      texts.addView(s, lp);
    }
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    if (!right.isEmpty())
    {
      TextView r = text(SMALL_SP + 1, true, c.accent);
      r.setText(right);
      r.setPadding(dp(10), 0, 0, 0);
      row.addView(r);
    }
    row.setOnClickListener(v -> action.run());
    return row;
  }

  @NonNull
  private View resultRow(@NonNull String title, @Nullable String type, @Nullable String region, @NonNull String dist,
                         boolean first, boolean nearest, @NonNull Runnable action)
  {
    MotoColors c = mHost.colors();
    LinearLayout wrap = new LinearLayout(mActivity);
    wrap.setOrientation(LinearLayout.VERTICAL);
    if (!first && !nearest)
    {
      View line = new View(mActivity);
      line.setBackgroundColor((c.textDim & 0x00FFFFFF) | 0x26000000);
      LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
      llp.leftMargin = dp(48);
      wrap.addView(line, llp);
    }
    LinearLayout row = new LinearLayout(mActivity);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(2), dp(12), dp(4), dp(12));
    android.util.TypedValue tv = new android.util.TypedValue();
    if (nearest)
    {
      row.setPadding(dp(10), dp(12), dp(12), dp(12));
      row.setBackground(MotoColors.rounded((c.accent & 0x00FFFFFF) | 0x1A000000, dp(16)));
    }
    else if (mActivity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true))
      row.setBackgroundResource(tv.resourceId);

    int[] style = categoryStyle(type == null ? "" : type);
    android.widget.ImageView icon = new android.widget.ImageView(mActivity);
    android.graphics.drawable.Drawable d = tinted(style[0], style[1]);
    if (d != null)
      icon.setImageDrawable(d);
    row.addView(icon, new LinearLayout.LayoutParams(dp(34), dp(34)));

    LinearLayout texts = new LinearLayout(mActivity);
    texts.setOrientation(LinearLayout.VERTICAL);
    TextView t = text(BODY_SP, false, c.text);
    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    t.setText(title);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(t);
    String sub = join(type, region);
    if (!sub.isEmpty())
    {
      TextView s = text(SMALL_SP, false, c.textDim);
      s.setText(sub);
      s.setSingleLine(true);
      s.setEllipsize(TextUtils.TruncateAt.END);
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(3);
      texts.addView(s, lp);
    }
    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    tlp.leftMargin = dp(14);
    row.addView(texts, tlp);

    if (!dist.isEmpty() || nearest)
    {
      LinearLayout right = new LinearLayout(mActivity);
      right.setOrientation(LinearLayout.VERTICAL);
      right.setGravity(Gravity.END);
      if (nearest)
      {
        TextView tag = text(SMALL_SP - 2, true, c.accent);
        tag.setText("Nearest");
        right.addView(tag);
      }
      if (!dist.isEmpty())
      {
        TextView r = text(SMALL_SP, nearest, nearest ? c.accent : c.textDim);
        r.setText(dist);
        r.setSingleLine(true);
        LinearLayout.LayoutParams dlp =
            new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (nearest)
          dlp.topMargin = dp(3);
        right.addView(r, dlp);
      }
      LinearLayout.LayoutParams rlp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      rlp.leftMargin = dp(10);
      row.addView(right, rlp);
    }
    row.setOnClickListener(v -> action.run());
    wrap.addView(row);
    if (nearest)
    {
      TextView others = text(SMALL_SP - 1, true, c.textDim);
      others.setText("MORE NEARBY");
      LinearLayout.LayoutParams olp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      olp.topMargin = dp(14);
      olp.bottomMargin = dp(2);
      olp.leftMargin = dp(4);
      wrap.addView(others, olp);
    }
    return wrap;
  }

  @NonNull
  private static int[] categoryStyle(@NonNull String type)
  {
    String t = type.toLowerCase(Locale.ROOT);
    if (t.contains("fuel") || t.contains("petrol") || t.contains("gas"))
      return new int[] {app.organicmaps.R.drawable.ic_category_fuel, 0xFFF57C00};
    if (t.contains("restaurant") || t.contains("food") || t.contains("cafe") || t.contains("bakery")
        || t.contains("fast"))
      return new int[] {app.organicmaps.R.drawable.ic_category_eat, 0xFFE53935};
    if (t.contains("parking"))
      return new int[] {app.organicmaps.R.drawable.ic_category_parking, 0xFF1E88E5};
    if (t.contains("atm") || t.contains("bank"))
      return new int[] {app.organicmaps.R.drawable.ic_category_atm, 0xFF43A047};
    if (t.contains("hospital") || t.contains("clinic") || t.contains("doctor"))
      return new int[] {app.organicmaps.R.drawable.ic_category_hospital, 0xFFD81B60};
    if (t.contains("pharmacy") || t.contains("chemist"))
      return new int[] {app.organicmaps.R.drawable.ic_category_pharmacy, 0xFF00897B};
    if (t.contains("mosque") || t.contains("worship") || t.contains("church") || t.contains("temple"))
      return new int[] {app.organicmaps.R.drawable.ic_category_tourism, 0xFF8E24AA};
    if (t.contains("hotel") || t.contains("guest") || t.contains("hostel"))
      return new int[] {app.organicmaps.R.drawable.ic_category_hotel, 0xFF5E35B1};
    if (t.contains("shop") || t.contains("mall") || t.contains("market") || t.contains("store"))
      return new int[] {app.organicmaps.R.drawable.ic_category_shopping, 0xFF00ACC1};
    if (t.contains("police"))
      return new int[] {app.organicmaps.R.drawable.ic_category_police, 0xFF3949AB};
    if (t.contains("bus") || t.contains("station") || t.contains("transport"))
      return new int[] {app.organicmaps.R.drawable.ic_category_transport, 0xFF546E7A};
    if (t.contains("toilet"))
      return new int[] {app.organicmaps.R.drawable.ic_category_toilet, 0xFF6D4C41};
    return new int[] {app.organicmaps.R.drawable.ic_category_tourism, 0xFF757575};
  }

  @Nullable
  private android.graphics.drawable.Drawable tinted(int res, int color)
  {
    android.graphics.drawable.Drawable d = androidx.core.content.ContextCompat.getDrawable(mActivity, res);
    if (d == null)
      return null;
    d = d.mutate();
    if (d instanceof android.graphics.drawable.LayerDrawable layers && layers.getNumberOfLayers() > 1)
      layers.getDrawable(0).setTint(color);
    else
      d.setTint(color);
    return d;
  }

  @NonNull
  private View sectionLabel(@NonNull String label)
  {
    TextView t = text(SMALL_SP, true, mHost.colors().textDim);
    t.setText(label.toUpperCase(Locale.ROOT));
    t.setPadding(dp(4), dp(8), 0, dp(6));
    return t;
  }

  @NonNull
  private LinearLayout.LayoutParams rowParams()
  {
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.bottomMargin = dp(6);
    return lp;
  }

  @NonNull
  private TextView button(@NonNull String label, boolean primary)
  {
    MotoColors c = mHost.colors();
    TextView b = text(primary ? 17 : 15, true, primary ? c.onAccent : c.text);
    b.setText(label);
    b.setGravity(Gravity.CENTER);
    b.setBackground(MotoColors.rounded(primary ? c.accent : c.surfaceHigh, dp(BUTTON_DP / 2)));
    return b;
  }

  @NonNull
  private TextView text(int sp, boolean bold, int color)
  {
    TextView t = new TextView(mActivity);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
    t.setTextColor(color);
    t.setIncludeFontPadding(false);
    return t;
  }

  @NonNull
  private static String join(@Nullable String a, @Nullable String b)
  {
    boolean ha = a != null && !a.isEmpty();
    boolean hb = b != null && !b.isEmpty();
    if (ha && hb)
      return a + "  ·  " + b;
    return ha ? a : hb ? b : "";
  }

  @NonNull
  private static String distanceTo(@Nullable Location loc, double lat, double lon)
  {
    if (loc == null)
      return "";
    float[] out = new float[1];
    Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), lat, lon, out);
    float m = out[0];
    if (m < 1000)
      return Math.round(m / 10f) * 10 + " m";
    if (m < 10000)
      return String.format(Locale.US, "%.1f km", m / 1000f);
    return Math.round(m / 1000f) + " km";
  }

  @NonNull
  private static String formatDuration(int seconds)
  {
    int minutes = Math.max(1, Math.round(seconds / 60f));
    if (minutes < 60)
      return minutes + " min";
    return minutes / 60 + " h " + minutes % 60 + " min";
  }

  private void showKeyboard()
  {
    if (mQuery == null)
      return;
    InputMethodManager imm = (InputMethodManager) mActivity.getSystemService(Context.INPUT_METHOD_SERVICE);
    if (imm != null)
      imm.showSoftInput(mQuery, InputMethodManager.SHOW_IMPLICIT);
  }

  private void hideKeyboard()
  {
    if (mQuery == null)
      return;
    InputMethodManager imm = (InputMethodManager) mActivity.getSystemService(Context.INPUT_METHOD_SERVICE);
    if (imm != null)
      imm.hideSoftInputFromWindow(mQuery.getWindowToken(), 0);
    mQuery.clearFocus();
  }

  private int dp(int v)
  {
    return Math.round(v * mActivity.getResources().getDisplayMetrics().density);
  }
}
