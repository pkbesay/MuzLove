package com.muzlove.backend;

import java.util.ArrayList;
import java.util.List;

public class SyncPlaylist {
    public String id;
    public String name;
    public int c1;
    public int c2;
    public List<Integer> trackIds = new ArrayList<>();
    public boolean deleted;
    public long updatedAt;

    public SyncPlaylist() {
    }
}
