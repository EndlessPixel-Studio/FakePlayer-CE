package io.github.endlesspixel.fakeplayer.core.autoschedule;

import org.jetbrains.annotations.Nullable;

/** 一次调度解析结果: 实际匹配到的场景与档位。 */
public record AutoSchedulePlan(String scene, @Nullable AutoScheduleProfile profile) {}
