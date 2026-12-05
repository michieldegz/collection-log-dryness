package com.skillingdryness.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Root of the bundled sources.json file. Field names mirror the JSON and are filled in by Gson.
 */
public class SourceDefinitions
{
	public List<SourceDefinition> sources = new ArrayList<>();
}
