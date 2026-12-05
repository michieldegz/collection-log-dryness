package com.skillingdryness.data;

/**
 * Either a fixed rate (oneIn) or a skilling pet rate: 1 / (base - 25 * level).
 */
public class RollDefinition
{
	public Double oneIn;
	public Integer base;
	public String skill;
}
