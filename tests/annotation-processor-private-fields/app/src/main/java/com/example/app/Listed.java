package com.example.app;

import com.example.library.Library;
import com.example.model.Model;
import org.gwtproject.event.shared.SimpleEventBus;

/**
 * Model comes from another reactor module, SimpleEventBus from a jar dependency (gwt-event), Library from a jar
 * with a {@code @GwtIncompatible} field.
 */
@ListFields({Model.class, SimpleEventBus.class, Library.class})
public interface Listed {
}
