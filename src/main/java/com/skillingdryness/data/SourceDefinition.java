package com.skillingdryness.data;

import java.util.ArrayList;
import java.util.List;

/**
 * One activity that can roll for collection log items, e.g. "Fishing" or "Wintertodt".
 */
public class SourceDefinition
{
	public String id;
	public String name;
	public String category;
	public List<String> items = new ArrayList<>();
	public List<TriggerDefinition> triggers = new ArrayList<>();
	public String note;
	/** Optional skill whose icon represents this source, e.g. FIREMAKING for Wintertodt. */
	public String iconSkill;
}
