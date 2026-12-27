#!/usr/bin/env bash
# An email when 70% of the AWS credits is used. Free. To run first, as soon as we are connected.
#   infra/2-spending-alert.sh me@example.com [credits]
# Credits: all the ones received so far, in dollars (100 at the start, 200 at most). Run it again when new ones are earned.
# A script and not a template like the others, because CloudFormation cannot create budgets in Stockholm.
set -euo pipefail
export AWS_PROFILE="${AWS_PROFILE:-jobfinder}" AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
email="${1:?Who gets the email?}"
credits="${2:-100}"
account=$(aws sts get-caller-identity --query Account --output text)

# One count for the 6 months of the Free plan: a monthly one would start again from zero every month.
# Credits left out: it counts what the services cost before the credits pay for them, otherwise it would always be zero
budget="{\"BudgetName\": \"jobfinder-credits\", \"BudgetType\": \"COST\", \"TimeUnit\": \"CUSTOM\",
  \"TimePeriod\": {\"Start\": \"2026-12-27T00:00:00Z\", \"End\": \"2027-06-27T00:00:00Z\"},
  \"BudgetLimit\": {\"Amount\": \"$credits\", \"Unit\": \"USD\"},
  \"CostTypes\": {\"IncludeCredit\": false, \"IncludeRefund\": false}}"

existing=$(aws budgets describe-budgets --account-id "$account" --query "Budgets[?BudgetName=='jobfinder-credits'].BudgetName" --output text) # "None" when there are no budgets at all
if [ "$existing" = "jobfinder-credits" ]; then
  aws budgets update-budget --account-id "$account" --new-budget "$budget"
else
  aws budgets create-budget --account-id "$account" --budget "$budget" --notifications-with-subscribers \
    "[{\"Notification\": {\"NotificationType\": \"ACTUAL\", \"ComparisonOperator\": \"GREATER_THAN\", \"Threshold\": 70, \"ThresholdType\": \"PERCENTAGE\"},
      \"Subscribers\": [{\"SubscriptionType\": \"EMAIL\", \"Address\": \"$email\"}]}]"
fi
echo "Email at 70% of $credits dollars"
