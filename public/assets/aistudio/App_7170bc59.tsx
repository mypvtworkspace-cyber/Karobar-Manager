/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import AppShell from './components/AppShell';
import { AppProvider, useApp } from './context/AppContext';
import AdvertiseView from './views/AdvertiseView';
import AiAdvisorView from './views/AiAdvisorView';
import BackupRestoreView from './views/BackupRestoreView';
import BestWholesalersView from './views/BestWholesalersView';
import ContactOwnerView from './views/ContactOwnerView';
import CustomerInsightsView from './views/CustomerInsightsView';
import DashboardView from './views/DashboardView';
import DiscoverWholesalersView from './views/DiscoverWholesalersView';
import KhataView from './views/KhataView';
import MoreSettingsView from './views/MoreSettingsView';
import OwnerControlCenterView from './views/OwnerControlCenterView';
import PosView from './views/PosView';
import ProductsView from './views/ProductsView';
import PurchasesReportsView from './views/PurchasesReportsView';
import WelcomeOnboardingView from './views/WelcomeOnboardingView';

function ScreenRouter() {
  const { screen } = useApp();

  if (screen === 'welcome') {
    return <WelcomeOnboardingView />;
  }

  if (screen === 'owner-center') {
    return <OwnerControlCenterView />;
  }

  const renderInner = () => {
    switch (screen) {
      case 'dashboard':
        return <DashboardView />;
      case 'pos':
        return <PosView />;
      case 'products':
        return <ProductsView />;
      case 'khata':
        return <KhataView />;
      case 'more':
        return <MoreSettingsView />;
      case 'purchases':
        return <PurchasesReportsView />;
      case 'insights':
        return <CustomerInsightsView />;
      case 'advisor':
        return <AiAdvisorView />;
      case 'best-wholesalers':
        return <BestWholesalersView />;
      case 'discover-wholesalers':
        return <DiscoverWholesalersView />;
      case 'advertise':
        return <AdvertiseView />;
      case 'contact-owner':
        return <ContactOwnerView />;
      case 'backup':
        return <BackupRestoreView />;
      default:
        return <DashboardView />;
    }
  };

  return <AppShell>{renderInner()}</AppShell>;
}

export default function App() {
  return (
    <AppProvider>
      <ScreenRouter />
    </AppProvider>
  );
}
