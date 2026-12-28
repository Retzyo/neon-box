package com.armsx3.core;

import java.util.*;

/** Collects what a package install added, so the new game can be started. */
public class GameRepository { public static final List<GameInfo> added = Collections.synchronizedList(new ArrayList<GameInfo>()); public static void add(GameInfo[] games, long progressId) { if (games != null) added.addAll(Arrays.asList(games)); } }
