using System;
using PosElectro.Desktop.Services;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    /// <summary>LinePOS: Microsoft Store license → app state (trial / full / locked).</summary>
    public class StoreLicenseTests
    {
        [Fact]
        public void Paid_license_is_full()
        {
            var (state, days) = StoreLicenseService.Evaluate(isActive: true, isTrial: false, TimeSpan.Zero);
            Assert.Equal(StoreLicenseState.Full, state);
            Assert.Equal(0, days);
        }

        [Fact]
        public void Running_trial_reports_days_left_rounded_up()
        {
            var (state, days) = StoreLicenseService.Evaluate(true, true, TimeSpan.FromDays(12.2));
            Assert.Equal(StoreLicenseState.Trial, state);
            Assert.Equal(13, days);
        }

        [Fact]
        public void Last_hours_of_trial_count_as_one_day()
        {
            Assert.Equal(1, StoreLicenseService.Evaluate(true, true, TimeSpan.FromHours(3)).DaysLeft);
        }

        [Theory]
        [InlineData(true)]
        [InlineData(false)]
        public void Inactive_license_locks_the_app(bool isTrial)
        {
            Assert.Equal(StoreLicenseState.Expired, StoreLicenseService.Evaluate(false, isTrial, TimeSpan.Zero).State);
        }

        [Theory]
        [InlineData(StoreLicenseState.Full)]
        [InlineData(StoreLicenseState.Trial)]
        [InlineData(StoreLicenseState.Expired)]
        public void Last_known_state_round_trips_through_settings(StoreLicenseState state)
        {
            Assert.Equal(state, StoreLicenseService.ParseState(StoreLicenseService.ToSetting(state)));
        }

        [Fact]
        public void Unpackaged_test_run_is_not_a_store_install()
        {
            Assert.False(StoreLicenseService.IsPackaged());
        }
    }
}
