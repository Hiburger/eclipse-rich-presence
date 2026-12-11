package com.gabriel.eclipse.discordpresence;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.core.resources.IResource;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IPageListener;
import org.eclipse.ui.IPartListener2;
import org.eclipse.ui.IWindowListener;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchPart;
import org.eclipse.ui.IWorkbenchPartReference;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;


// Hooks into the workbench and publishes the active editor/project to Discord:

public final class Activator implements BundleActivator {

    private final Map<IWorkbenchWindow, Boolean> attachedWindows = new ConcurrentHashMap<>();
    private final Map<IWorkbenchPage, IPartListener2> partListeners = new ConcurrentHashMap<>();
    private final AtomicBoolean hooked = new AtomicBoolean();
    private final long startedAt = Instant.now().getEpochSecond();

    private volatile DiscordIpcClient discord;
    private volatile boolean hideFile;
    private volatile boolean hideProject;

    private IWindowListener windowListener;
    private IPageListener pageListener;

    @Override
    public void start(BundleContext context) {
        hideFile = Boolean.getBoolean("discord.presence.hideFile");
        hideProject = Boolean.getBoolean("discord.presence.hideProject");

        DiscordIpcClient client = new DiscordIpcClient();
        discord = client;
        client.start();

        Thread startup = new Thread(this::waitForWorkbench, "Discord Rich Presence startup");
        startup.setDaemon(true);
        startup.start();
    }

    @Override
    public void stop(BundleContext context) {
        hooked.set(false);

        if (PlatformUI.isWorkbenchRunning()) {
            try {
                PlatformUI.getWorkbench().getDisplay().syncExec(this::detachAll);
            } catch (RuntimeException ignored) {
            }
        }

        DiscordIpcClient client = discord;
        discord = null;
        if (client != null) {
            client.stop();
        }
    }

    private void waitForWorkbench() {
        try {
            while (!PlatformUI.isWorkbenchRunning()) {
                Thread.sleep(200);
            }
            Display display = PlatformUI.getWorkbench().getDisplay();
            display.asyncExec(this::hookWorkbench);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IllegalStateException e) {
            // IDE shutting down
        }
    }

    private void hookWorkbench() {
        if (!hooked.compareAndSet(false, true)) {
            return;
        }

        IWorkbench workbench = PlatformUI.getWorkbench();

        windowListener = new IWindowListener() {
            @Override
            public void windowActivated(IWorkbenchWindow window) {
                attach(window);
                refresh(window);
            }

            @Override
            public void windowDeactivated(IWorkbenchWindow window) {
            }

            @Override
            public void windowClosed(IWorkbenchWindow window) {
                detach(window);
            }

            @Override
            public void windowOpened(IWorkbenchWindow window) {
                attach(window);
            }
        };

        pageListener = new IPageListener() {
            @Override
            public void pageActivated(IWorkbenchPage page) {
                attach(page);
                refresh(page.getWorkbenchWindow());
            }

            @Override
            public void pageOpened(IWorkbenchPage page) {
                attach(page);
            }

            @Override
            public void pageClosed(IWorkbenchPage page) {
                detach(page);
            }
        };

        workbench.addWindowListener(windowListener);
        for (IWorkbenchWindow window : workbench.getWorkbenchWindows()) {
            attach(window);
        }
        refresh(workbench.getActiveWorkbenchWindow());
    }

    private void attach(IWorkbenchWindow window) {
        if (window == null) {
            return;
        }
        if (attachedWindows.putIfAbsent(window, Boolean.TRUE) == null && pageListener != null) {
            window.addPageListener(pageListener);
        }
        for (IWorkbenchPage page : window.getPages()) {
            attach(page);
        }
    }

    private void attach(IWorkbenchPage page) {
        if (page == null) {
            return;
        }
        partListeners.computeIfAbsent(page, current -> {
            IPartListener2 listener = new IPartListener2() {
                @Override
                public void partActivated(IWorkbenchPartReference partRef) {
                    refresh(current.getWorkbenchWindow());
                }

                @Override
                public void partBroughtToTop(IWorkbenchPartReference partRef) {
                    refresh(current.getWorkbenchWindow());
                }

                @Override
                public void partInputChanged(IWorkbenchPartReference partRef) {
                    refresh(current.getWorkbenchWindow());
                }

                @Override
                public void partVisible(IWorkbenchPartReference partRef) {
                    if (partRef.getPart(false) instanceof IEditorPart) {
                        refresh(current.getWorkbenchWindow());
                    }
                }

                @Override
                public void partClosed(IWorkbenchPartReference partRef) {
                    refresh(current.getWorkbenchWindow());
                }

                @Override
                public void partOpened(IWorkbenchPartReference partRef) {
                    // Not needed.
                }

                @Override
                public void partDeactivated(IWorkbenchPartReference partRef) {
                    // Activation of the next part refreshes the presence.
                }

                @Override
                public void partHidden(IWorkbenchPartReference partRef) {
                    // Not needed.
                }
            };
            current.addPartListener(listener);
            return listener;
        });
    }

    private void refresh(IWorkbenchWindow window) {
        DiscordIpcClient client = discord;
        if (client == null) {
            return;
        }

        Display display = Display.getCurrent();
        if (display == null) {
            Display workbenchDisplay = PlatformUI.isWorkbenchRunning() ? PlatformUI.getWorkbench().getDisplay() : null;
            if (workbenchDisplay != null) {
                workbenchDisplay.asyncExec(() -> refresh(window));
            }
            return;
        }

        if (window == null || window != PlatformUI.getWorkbench().getActiveWorkbenchWindow()) {
            return;
        }

        client.offer(activityFor(window.getActivePage()));
    }

    private Activity activityFor(IWorkbenchPage page) {
        if (page == null) {
            return new Activity("In Eclipse IDE", null, null, null, startedAt);
        }

        IEditorPart editor = page.getActiveEditor();
        if (editor == null) {
            IWorkbenchPart part = page.getActivePart();
            String title = part == null ? null : part.getTitle();
            String state = title == null || title.isBlank() ? null : "Viewing " + title;
            return new Activity("In Eclipse IDE", state, null, null, startedAt);
        }

        IEditorInput input = editor.getEditorInput();
        String fileName = input == null ? editor.getTitle() : input.getName();

        String projectName = null;
        if (input != null) {
            IResource resource = input.getAdapter(IResource.class);
            if (resource != null && resource.getProject() != null) {
                projectName = resource.getProject().getName();
            }
        }

        LanguageAssets.Language language = LanguageAssets.forFileName(fileName);

        String details = hideFile ? "Editing in Eclipse IDE" : "Editing " + fileName;
        String state = hideProject || projectName == null ? null : "Working on " + projectName;

        return new Activity(details, state, language.key(), language.name(), startedAt);
    }

    private void detach(IWorkbenchWindow window) {
        if (window == null) {
            return;
        }
        attachedWindows.remove(window);
        if (pageListener != null) {
            window.removePageListener(pageListener);
        }
        for (IWorkbenchPage page : window.getPages()) {
            detach(page);
        }
    }

    private void detach(IWorkbenchPage page) {
        if (page == null) {
            return;
        }
        IPartListener2 listener = partListeners.remove(page);
        if (listener != null) {
            page.removePartListener(listener);
        }
    }

    private void detachAll() {
        IWorkbench workbench = PlatformUI.getWorkbench();
        if (windowListener != null) {
            workbench.removeWindowListener(windowListener);
            windowListener = null;
        }
        for (IWorkbenchWindow window : attachedWindows.keySet().toArray(IWorkbenchWindow[]::new)) {
            detach(window);
        }
        for (IWorkbenchPage page : partListeners.keySet().toArray(IWorkbenchPage[]::new)) {
            detach(page);
        }
    }
}
