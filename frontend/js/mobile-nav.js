/**
 * CodeSync Responsive Mobile Navigation Drawer
 * Turns the desktop left <aside> rail into a slide-over drawer on < 1024px viewports
 * and injects a consistent hamburger button + backdrop across all authenticated pages.
 */
(function () {
  'use strict';

  function initMobileNav() {
    const body = document.body;
    if (!body) return;
    body.classList.add('overflow-x-hidden');

    const sidebar = body.querySelector(':scope > aside');
    const header = body.querySelector('header');
    if (!sidebar || !header) return;

    sidebar.id = sidebar.id || 'app-sidebar';
    sidebar.classList.remove('hidden');
    sidebar.classList.add(
      'flex',
      '-translate-x-full',
      'lg:translate-x-0',
      'transition-transform',
      'duration-200',
      'ease-out'
    );

    // Ensure main fixed headers adjust cleanly when sidebar hides on mobile
    if (header.classList.contains('left-64')) {
      header.classList.remove('left-64');
      header.classList.add('left-0', 'lg:left-64');
    }

    // Create dark backdrop behind slide-over drawer
    let backdrop = document.getElementById('mobile-nav-backdrop');
    if (!backdrop) {
      backdrop = document.createElement('div');
      backdrop.id = 'mobile-nav-backdrop';
      backdrop.className = 'fixed inset-0 bg-slate-950/50 backdrop-blur-[2px] z-40 hidden lg:hidden transition-opacity';
      backdrop.setAttribute('aria-hidden', 'true');
      body.appendChild(backdrop);
    }

    // Add mobile close button inside sidebar top bar if missing
    const brandRow = sidebar.querySelector('div > div');
    if (brandRow && !document.getElementById('mobile-nav-close-btn')) {
      brandRow.classList.add('justify-between');
      const closeBtn = document.createElement('button');
      closeBtn.id = 'mobile-nav-close-btn';
      closeBtn.type = 'button';
      closeBtn.setAttribute('aria-label', 'Close navigation menu');
      closeBtn.className = 'lg:hidden p-1.5 rounded-lg text-on-surface-variant hover:bg-surface-container-high hover:text-on-surface cursor-pointer';
      closeBtn.innerHTML = '<span class="material-symbols-outlined text-[20px]">close</span>';
      brandRow.appendChild(closeBtn);
      closeBtn.addEventListener('click', closeDrawer);
    }

    // Add hamburger menu toggle button at start of top header on < lg screens
    let toggleBtn = document.getElementById('mobile-menu-btn');
    if (!toggleBtn) {
      // On chat.html, replace the old mobile back link with the unified drawer toggle
      const chatBack = header.querySelector('a[href="dashboard.html"].lg\\:hidden');
      toggleBtn = document.createElement('button');
      toggleBtn.id = 'mobile-menu-btn';
      toggleBtn.type = 'button';
      toggleBtn.setAttribute('aria-label', 'Open navigation menu');
      toggleBtn.setAttribute('aria-expanded', 'false');
      toggleBtn.className = 'lg:hidden p-2 mr-1.5 rounded-xl bg-surface-container-low hover:bg-surface-container-high text-on-surface transition-colors shrink-0 cursor-pointer';
      toggleBtn.innerHTML = '<span class="material-symbols-outlined text-[22px] block">menu</span>';

      if (chatBack && chatBack.parentElement) {
        chatBack.replaceWith(toggleBtn);
      } else {
        header.insertBefore(toggleBtn, header.firstChild);
      }
    }

    function openDrawer() {
      sidebar.classList.remove('-translate-x-full');
      sidebar.classList.add('translate-x-0');
      backdrop.classList.remove('hidden');
      toggleBtn.setAttribute('aria-expanded', 'true');
      body.style.overflow = 'hidden';
    }

    function closeDrawer() {
      sidebar.classList.add('-translate-x-full');
      sidebar.classList.remove('translate-x-0');
      backdrop.classList.add('hidden');
      toggleBtn.setAttribute('aria-expanded', 'false');
      body.style.overflow = '';
    }

    toggleBtn.addEventListener('click', () => {
      const isOpen = !sidebar.classList.contains('-translate-x-full');
      if (isOpen) closeDrawer();
      else openDrawer();
    });

    backdrop.addEventListener('click', closeDrawer);

    sidebar.querySelectorAll('nav a').forEach((link) => {
      link.addEventListener('click', () => {
        if (window.innerWidth < 1024) closeDrawer();
      });
    });

    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && window.innerWidth < 1024 && !sidebar.classList.contains('-translate-x-full')) {
        closeDrawer();
      }
    });

    window.addEventListener('resize', () => {
      if (window.innerWidth >= 1024) {
        backdrop.classList.add('hidden');
        body.style.overflow = '';
      }
    });

    // Global header search shortcut (Cmd/Ctrl+K) + Enter navigation
    const headerSearch = header.querySelector('input[placeholder*="Search"]');
    if (headerSearch) {
      headerSearch.addEventListener('keydown', (e) => {
        if (e.key === 'Enter') {
          const q = headerSearch.value.trim();
          if (q) {
            window.location.href = `projectmanagement.html?q=${encodeURIComponent(q)}`;
          }
        }
      });
      document.addEventListener('keydown', (e) => {
        if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
          e.preventDefault();
          headerSearch.focus();
          headerSearch.select();
        }
      });
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initMobileNav);
  } else {
    initMobileNav();
  }
})();
